package io.iridium4j.codegen.test;

import lombok.NonNull;

import javax.annotation.processing.Processor;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Reusable in-process {@code javac} harness for testing Iridium annotation
 * processors without duplicating {@link JavaCompiler} boilerplate or mocking
 * {@code javax.lang.model}.
 */
public final class CompilationTester {

  private CompilationTester() {
  }

  /**
   * Compiles {@code sources} with a single annotation processor.
   *
   * @param processor annotation processor to run
   * @param sources   in-memory Java sources
   * @return compilation outcome
   */
  public static CompilationResult compile(
      final Processor processor,
      final SourceFile... sources
  ) {
    Objects.requireNonNull(processor, "processor must not be null");
    Objects.requireNonNull(sources, "sources must not be null");
    return compile(List.of(processor), List.of(), List.of(sources));
  }

  /**
   * Compiles {@code sources} with a single annotation processor and extra
   * {@code javac} options (e.g. {@code "-Airidium.codegen.scope=test"}).
   *
   * @param processor    annotation processor to run
   * @param extraOptions additional {@code javac} command-line options
   * @param sources      in-memory Java sources
   * @return compilation outcome
   */
  public static CompilationResult compile(
      final @NonNull Processor processor,
      final @NonNull List<String> extraOptions,
      final SourceFile... sources
  ) {
    return compile(List.of(processor), extraOptions, List.of(sources));
  }

  /**
   * Compiles {@code sources} with the given annotation processors.
   *
   * @param processors annotation processors to run
   * @param sources    in-memory Java sources
   * @return compilation outcome
   */
  public static CompilationResult compile(
      final List<Processor> processors,
      final SourceFile... sources
  ) {
    Objects.requireNonNull(sources, "sources must not be null");
    return compile(processors, List.of(), List.of(sources));
  }

  /**
   * Compiles {@code sources} with the given annotation processors.
   *
   * @param processors annotation processors to run
   * @param sources    in-memory Java sources
   * @return compilation outcome
   */
  public static CompilationResult compile(
      final List<Processor> processors,
      final List<SourceFile> sources
  ) {
    return compile(processors, List.of(), sources);
  }

  /**
   * Compiles {@code sources} with the given annotation processors and extra
   * {@code javac} options.
   *
   * @param processors   annotation processors to run
   * @param extraOptions additional {@code javac} options (e.g. {@code -Akey=value})
   * @param sources      in-memory Java sources
   * @return compilation outcome
   */
  public static CompilationResult compile(
      final @NonNull List<Processor> processors,
      final @NonNull List<String> extraOptions,
      final @NonNull List<SourceFile> sources
  ) {
    final JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
    if (compiler == null) {
      throw new IllegalStateException("No system JavaCompiler available (ensure running on a JDK)");
    }

    try {
      final Path rootDir = Files.createTempDirectory("iridium-compile-test-");
      final Path inputDir = Files.createDirectories(rootDir.resolve("src"));
      final Path generatedDir = Files.createDirectories(rootDir.resolve("generated"));
      final Path classesDir = Files.createDirectories(rootDir.resolve("classes"));

      final List<Path> written = new ArrayList<>(sources.size());
      for (final SourceFile source : sources) {
        final Path file = inputDir.resolve(source.relativePath());
        Files.createDirectories(file.getParent());
        Files.writeString(file, source.content(), StandardCharsets.UTF_8);
        written.add(file);
      }

      final DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
      final List<String> options = new ArrayList<>();
      options.add("-classpath");
      options.add(System.getProperty("java.class.path"));
      options.add("-parameters");
      options.add("-s");
      options.add(generatedDir.toString());
      options.add("-d");
      options.add(classesDir.toString());
      options.addAll(extraOptions);

      final boolean succeeded;
      try (final StandardJavaFileManager fileManager = compiler.getStandardFileManager(
          diagnostics, null, StandardCharsets.UTF_8)) {
        final Iterable<? extends JavaFileObject> units = fileManager.getJavaFileObjectsFromPaths(written);
        final JavaCompiler.CompilationTask task = compiler.getTask(
            null, fileManager, diagnostics, options, null, units
        );
        task.setProcessors(processors);
        succeeded = Boolean.TRUE.equals(task.call());
      }

      return new CompilationResult(succeeded, diagnostics.getDiagnostics(), rootDir, generatedDir, classesDir);
    } catch (final IOException failure) {
      throw new IllegalStateException("Failed to prepare compilation test workspace", failure);
    }
  }
}
