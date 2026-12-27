package io.iridium4j.codegen.test;

import javax.tools.Diagnostic;
import javax.tools.JavaFileObject;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Outcome of a {@link CompilationTester} run with assertions, generated-file
 * inspection, and isolated class loading.
 */
public final class CompilationResult implements AutoCloseable {

  private final boolean succeeded;
  private final List<Diagnostic<? extends JavaFileObject>> diagnostics;
  private final Path rootDir;
  private final Path classesDir;
  private final Path sourcesDir;
  private URLClassLoader classLoader;

  /**
   * Creates a compilation result wrapping the compiler outcome and temporary
   * output directories.
   *
   * @param succeeded   whether {@code javac} succeeded without errors
   * @param diagnostics compiler diagnostics produced during compilation
   * @param rootDir     temporary workspace root directory to clean up on close
   * @param sourcesDir  directory containing generated source files
   * @param classesDir  directory containing compiled class files
   */
  CompilationResult(
      final boolean succeeded,
      final List<Diagnostic<? extends JavaFileObject>> diagnostics,
      final Path rootDir,
      final Path sourcesDir,
      final Path classesDir
  ) {
    this.succeeded = succeeded;
    this.diagnostics = List.copyOf(diagnostics);
    this.rootDir = rootDir;
    this.sourcesDir = sourcesDir;
    this.classesDir = classesDir;
  }

  /**
   * Returns whether {@code javac} succeeded.
   *
   * @return {@code true} on success
   */
  public boolean succeeded() {
    return this.succeeded;
  }

  /**
   * Returns all compiler diagnostics.
   *
   * @return immutable diagnostic list
   */
  public List<Diagnostic<? extends JavaFileObject>> diagnostics() {
    return this.diagnostics;
  }

  /**
   * Returns the compiled output directory.
   *
   * @return classes directory
   */
  public Path classesDir() {
    return this.classesDir;
  }

  /**
   * Returns the generated source output directory.
   *
   * @return generated sources directory
   */
  public Path sourcesDir() {
    return this.sourcesDir;
  }

  /**
   * Asserts that compilation succeeded with no errors.
   *
   * @return this result
   */
  public CompilationResult assertSucceeded() {
    if (!this.succeeded) {
      throw new AssertionError("Compilation failed:\n" + this.formatDiagnostics());
    }
    return this;
  }

  /**
   * Asserts that compilation failed with at least one error.
   *
   * @return this result
   */
  public CompilationResult assertFailed() {
    if (this.succeeded) {
      throw new AssertionError("Expected compilation to fail, but it succeeded");
    }
    return this;
  }

  /**
   * Asserts that at least one error diagnostic contains {@code substring}.
   *
   * @param substring expected error text
   * @return this result
   */
  public CompilationResult assertErrorContaining(final String substring) {
    Objects.requireNonNull(substring, "substring must not be null");
    final boolean found = this.diagnostics.stream()
        .filter(d -> d.getKind() == Diagnostic.Kind.ERROR)
        .anyMatch(d -> d.getMessage(Locale.ROOT).contains(substring));
    if (!found) {
      throw new AssertionError(
          String.format("Expected compilation error containing '%s' but diagnostics were:\n%s",
              substring, this.formatDiagnostics())
      );
    }
    return this;
  }

  /**
   * Asserts that a generated source or compiled class file exists under
   * {@code sourcesDir} or {@code classesDir}.
   *
   * @param relativePath relative file path (e.g. {@code app/gen/bean/BeanRegistrarGenerated.java})
   * @return this result
   */
  public CompilationResult assertGeneratedFile(final String relativePath) {
    Objects.requireNonNull(relativePath, "relativePath must not be null");
    final Path inClasses = this.classesDir.resolve(relativePath);
    final Path inSources = this.sourcesDir.resolve(relativePath);
    if (!Files.exists(inClasses) && !Files.exists(inSources)) {
      throw new AssertionError(
          String.format("Expected generated file '%s' in %s or %s",
              relativePath, this.classesDir, this.sourcesDir)
      );
    }
    return this;
  }

  /**
   * Loads a compiled class from an isolated {@link URLClassLoader} parented to
   * the current class loader.
   *
   * @param qualifiedName fully qualified class name
   * @return the loaded class
   */
  public Class<?> loadClass(final String qualifiedName) {
    Objects.requireNonNull(qualifiedName, "qualifiedName must not be null");
    try {
      if (this.classLoader == null) {
        this.classLoader = new URLClassLoader(
            new URL[] { this.classesDir.toUri().toURL() },
            CompilationResult.class.getClassLoader()
        );
      }
      return this.classLoader.loadClass(qualifiedName);
    } catch (final Exception failure) {
      throw new IllegalStateException("Failed to load compiled class " + qualifiedName, failure);
    }
  }

  /**
   * Reads a generated file's UTF-8 contents from {@code sourcesDir} or
   * {@code classesDir}.
   *
   * @param relativePath relative file path
   * @return file contents
   */
  public String readGeneratedFile(final String relativePath) {
    Objects.requireNonNull(relativePath, "relativePath must not be null");
    final Path inSources = this.sourcesDir.resolve(relativePath);
    final Path target = Files.exists(inSources) ? inSources : this.classesDir.resolve(relativePath);
    try {
      return Files.readString(target);
    } catch (final IOException failure) {
      throw new IllegalStateException("Failed to read generated file " + relativePath, failure);
    }
  }

  private String formatDiagnostics() {
    return this.diagnostics.stream()
        .map(d -> d.getKind() + ": " + d.getMessage(Locale.ROOT))
        .collect(Collectors.joining("\n"));
  }

  @Override
  public void close() {
    if (this.classLoader != null) {
      try {
        this.classLoader.close();
      } catch (final IOException ignored) {
      }
    }

    if (Files.exists(this.rootDir)) {
      try {
        Files.walkFileTree(this.rootDir, new SimpleFileVisitor<>() {
          @Override
          public FileVisitResult visitFile(final Path file, final BasicFileAttributes attrs) throws IOException {
            Files.deleteIfExists(file);
            return FileVisitResult.CONTINUE;
          }

          @Override
          public FileVisitResult postVisitDirectory(final Path dir, final IOException exc) throws IOException {
            Files.deleteIfExists(dir);
            return FileVisitResult.CONTINUE;
          }
        });
      } catch (final IOException ignored) {
      }
    }
  }
}
