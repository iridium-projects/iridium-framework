package io.iridium4j.codegen.write;

import io.iridium4j.forgery.Forgery;
import io.iridium4j.forgery.SourceFile;
import io.iridium4j.forgery.jodist.JodistBackend;
import io.iridium4j.forgery.model.AnnotationUse;
import io.iridium4j.forgery.model.TypeRef;
import io.iridium4j.forgery.spi.JavaSourceBackend;
import io.iridium4j.forgery.type.AnnotationUseBuilder;
import io.iridium4j.forgery.type.ClassBuilder;
import io.iridium4j.codegen.Generated;

import javax.annotation.processing.Filer;
import javax.lang.model.element.Element;
import javax.tools.StandardLocation;
import java.io.IOException;
import java.io.Writer;
import java.time.Instant;
import java.util.function.Consumer;

/**
 * Writes generated Java sources and service files through the Forgery backend.
 *
 * <p>All methods are stateless; the class is a static utility holder.
 */
public final class SourceWriter {

  private static final String DEFAULT_AUTHOR = "Iridium";
  private static final JavaSourceBackend BACKEND = new JodistBackend();

  private SourceWriter() {
  }

  /**
   * Configures a class builder for a generated type, marking it public, final
   * and {@link Generated}.
   *
   * @param type the class builder to configure
   * @param configure additional configuration applied after the baseline
   */
  public static void generatedClass(final ClassBuilder type, final Consumer<ClassBuilder> configure) {
    generatedClass(type, DEFAULT_AUTHOR, configure);
  }

  /**
   * Configures a class builder for a generated type, marking it public, final
   * and {@link Generated} with the given author and current timestamp.
   *
   * @param type the class builder to configure
   * @param author the generating module or tool name
   * @param configure additional configuration applied after the baseline
   */
  public static void generatedClass(final ClassBuilder type, final String author, final Consumer<ClassBuilder> configure) {
    type.public_().final_();
    type.annotation(generated(author));
    configure.accept(type);
  }

  /**
   * Creates a nested-type factory that marks generated nested classes
   * {@link Generated}.
   *
   * @param owner the enclosing class builder
   * @return a factory for nested types
   */
  public static NestedTypes nested(final ClassBuilder owner) {
    return nested(owner, DEFAULT_AUTHOR);
  }

  /**
   * Creates a nested-type factory that marks generated nested classes
   * {@link Generated} with the given author and current timestamp.
   *
   * @param owner the enclosing class builder
   * @param author the generating module or tool name
   * @return a factory for nested types
   */
  public static NestedTypes nested(final ClassBuilder owner, final String author) {
    return (name, configure) -> {
      owner.nestedClass(name, nested -> {
        nested.private_().static_().final_();
        nested.annotation(generated(author));
        configure.accept(nested);
      });
      return TypeRef.of(name);
    };
  }

  private static AnnotationUse generated(final String author) {
    final String resolvedAuthor = author == null || author.isBlank() ? DEFAULT_AUTHOR : author;
    return new AnnotationUseBuilder(TypeRef.of(Generated.class))
      .member("author", resolvedAuthor)
      .member("date", Instant.now().toString())
      .build();
  }

  /**
   * Writes a generated Java source file.
   *
   * @param filer the file creator
   * @param pkg the package of the generated type
   * @param name the simple name of the generated type
   * @param configure callback that populates the class
   * @param originatingElements the originating elements for incremental
   *     compilation
   */
  public static void writeJava(
    final Filer filer,
    final String pkg,
    final String name,
    final Consumer<ClassBuilder> configure,
    final Element... originatingElements
  ) {
    writeJava(filer, pkg, name, DEFAULT_AUTHOR, configure, originatingElements);
  }

  /**
   * Writes a generated Java source file attributed to the given author with the
   * current timestamp.
   *
   * @param filer the file creator
   * @param pkg the package of the generated type
   * @param name the simple name of the generated type
   * @param author the generating module or tool name
   * @param configure callback that populates the class
   * @param originatingElements the originating elements for incremental
   *     compilation
   */
  public static void writeJava(
    final Filer filer,
    final String pkg,
    final String name,
    final String author,
    final Consumer<ClassBuilder> configure,
    final Element... originatingElements
  ) {
    final SourceFile file = Forgery.file(pkg, source -> source.class_(name, type -> generatedClass(type, author, configure)));
    final String fqcn = pkg == null || pkg.isEmpty() ? name : pkg + "." + name;
    try {
      final var javaFile = filer.createSourceFile(fqcn, originatingElements);
      try (final Writer writer = javaFile.openWriter()) {
        writer.write(BACKEND.render(file));
      }
    } catch (final IOException e) {
      throw new RuntimeException("Failed to generate " + fqcn, e);
    }
  }

  /**
   * Writes a {@code META-INF/services} entry for the given service class.
   *
   * @param filer the file creator
   * @param service the service interface
   * @param implFqcn the implementation's fully qualified name
   * @param originatingElements the originating elements for incremental
   *     compilation
   */
  public static void writeService(
    final Filer filer,
    final Class<?> service,
    final String implFqcn,
    final Element... originatingElements
  ) {
    writeService(filer, service.getName(), implFqcn, originatingElements);
  }

  /**
   * Writes a {@code META-INF/services} entry for the named service.
   *
   * @param filer the file creator
   * @param serviceName the service's fully qualified name
   * @param implFqcn the implementation's fully qualified name
   * @param originatingElements the originating elements for incremental
   *     compilation
   */
  public static void writeService(
    final Filer filer,
    final String serviceName,
    final String implFqcn,
    final Element... originatingElements
  ) {
    try {
      final var file = filer.createResource(StandardLocation.CLASS_OUTPUT, "", "META-INF/services/" + serviceName, originatingElements);
      try (final Writer writer = file.openWriter()) {
        writer.write(implFqcn);
        writer.write(System.lineSeparator());
      }
    } catch (final IOException e) {
      throw new RuntimeException("Failed to write service file for " + serviceName, e);
    }
  }
}
