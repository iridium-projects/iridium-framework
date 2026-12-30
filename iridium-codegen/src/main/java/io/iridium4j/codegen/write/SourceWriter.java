package io.iridium4j.codegen.write;

import io.iridium4j.codegen.Generated;
import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.model.Elements;
import io.iridium4j.forgery.Forgery;
import io.iridium4j.forgery.SourceFile;
import io.iridium4j.forgery.jodist.JodistBackend;
import io.iridium4j.forgery.model.AnnotationUse;
import io.iridium4j.forgery.model.TypeRef;
import io.iridium4j.forgery.spi.JavaSourceBackend;
import io.iridium4j.forgery.type.AnnotationUseBuilder;
import io.iridium4j.forgery.type.ClassBuilder;
import io.iridium4j.forgery.type.InterfaceBuilder;
import io.iridium4j.forgery.type.RecordBuilder;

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
 * <p>Generated {@link Generated} annotations omit {@code date} by default for
 * reproducible builds; pass {@code includeTimestamp = true} or enable compiler
 * option {@code -Airidium.codegen.timestamps=true} to emit ISO-8601 timestamps.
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
   * @param type      the class builder to configure
   * @param configure additional configuration applied after the baseline
   */
  public static void generatedClass(final ClassBuilder type, final Consumer<ClassBuilder> configure) {
    generatedClass(type, DEFAULT_AUTHOR, false, configure);
  }

  /**
   * Configures a class builder for a generated type, marking it public, final
   * and {@link Generated} with the given author.
   *
   * @param type      the class builder to configure
   * @param author    the generating module or tool name
   * @param configure additional configuration applied after the baseline
   */
  public static void generatedClass(final ClassBuilder type, final String author, final Consumer<ClassBuilder> configure) {
    generatedClass(type, author, false, configure);
  }

  /**
   * Configures a class builder for a generated type, marking it public, final
   * and {@link Generated} with the given author and optional timestamp.
   *
   * @param type             the class builder to configure
   * @param author           the generating module or tool name
   * @param includeTimestamp whether to include a {@code date} attribute
   * @param configure        additional configuration applied after the baseline
   */
  public static void generatedClass(
    final ClassBuilder type,
    final String author,
    final boolean includeTimestamp,
    final Consumer<ClassBuilder> configure
  ) {
    type.public_().final_();
    type.annotation(generated(author, includeTimestamp));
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
    return nested(owner, DEFAULT_AUTHOR, false);
  }

  /**
   * Creates a nested-type factory that marks generated nested classes
   * {@link Generated} with the given author.
   *
   * @param owner  the enclosing class builder
   * @param author the generating module or tool name
   * @return a factory for nested types
   */
  public static NestedTypes nested(final ClassBuilder owner, final String author) {
    return nested(owner, author, false);
  }

  /**
   * Creates a nested-type factory that marks generated nested classes
   * {@link Generated} with the given author and optional timestamp.
   *
   * @param owner            the enclosing class builder
   * @param author           the generating module or tool name
   * @param includeTimestamp whether to include a {@code date} attribute
   * @return a factory for nested types
   */
  public static NestedTypes nested(final ClassBuilder owner, final String author, final boolean includeTimestamp) {
    return (name, configure) -> {
      owner.nestedClass(name, nested -> {
        nested.private_().static_().final_();
        nested.annotation(generated(author, includeTimestamp));
        configure.accept(nested);
      });
      return TypeRef.of(name);
    };
  }

  private static AnnotationUse generated(final String author, final boolean includeTimestamp) {
    final String resolvedAuthor = author == null || author.isBlank() ? DEFAULT_AUTHOR : author;
    final AnnotationUseBuilder builder = new AnnotationUseBuilder(TypeRef.of(Generated.class))
      .member("author", resolvedAuthor);
    if (includeTimestamp) {
      builder.member("date", Instant.now().toString());
    }
    return builder.build();
  }

  /**
   * Writes a generated Java source file using {@code processing}'s filer and
   * timestamp option.
   *
   * @param processing          the current processing context
   * @param pkg                 the package of the generated type
   * @param name                the simple name of the generated type
   * @param configure           callback that populates the class
   * @param originatingElements originating elements for incremental compilation
   */
  public static void writeJava(
    final Processing processing,
    final String pkg,
    final String name,
    final Consumer<ClassBuilder> configure,
    final Element... originatingElements
  ) {
    writeJava(processing, pkg, name, DEFAULT_AUTHOR, configure, originatingElements);
  }

  /**
   * Writes a generated Java source file attributed to {@code author} using
   * {@code processing}'s filer and timestamp option.
   *
   * @param processing          the current processing context
   * @param pkg                 the package of the generated type
   * @param name                the simple name of the generated type
   * @param author              the generating module or tool name
   * @param configure           callback that populates the class
   * @param originatingElements originating elements for incremental compilation
   */
  public static void writeJava(
    final Processing processing,
    final String pkg,
    final String name,
    final String author,
    final Consumer<ClassBuilder> configure,
    final Element... originatingElements
  ) {
    writeJava(
      processing.filer(),
      pkg,
      name,
      author,
      Elements.includeTimestamps(processing),
      configure,
      originatingElements
    );
  }

  /**
   * Writes a generated Java source file.
   *
   * @param filer               the file creator
   * @param pkg                 the package of the generated type
   * @param name                the simple name of the generated type
   * @param configure           callback that populates the class
   * @param originatingElements originating elements for incremental compilation
   */
  public static void writeJava(
    final Filer filer,
    final String pkg,
    final String name,
    final Consumer<ClassBuilder> configure,
    final Element... originatingElements
  ) {
    writeJava(filer, pkg, name, DEFAULT_AUTHOR, false, configure, originatingElements);
  }

  /**
   * Writes a generated Java source file attributed to the given author.
   *
   * @param filer               the file creator
   * @param pkg                 the package of the generated type
   * @param name                the simple name of the generated type
   * @param author              the generating module or tool name
   * @param configure           callback that populates the class
   * @param originatingElements originating elements for incremental compilation
   */
  public static void writeJava(
    final Filer filer,
    final String pkg,
    final String name,
    final String author,
    final Consumer<ClassBuilder> configure,
    final Element... originatingElements
  ) {
    writeJava(filer, pkg, name, author, false, configure, originatingElements);
  }

  /**
   * Writes a generated Java source file attributed to the given author with
   * optional timestamp emission.
   *
   * @param filer               the file creator
   * @param pkg                 the package of the generated type
   * @param name                the simple name of the generated type
   * @param author              the generating module or tool name
   * @param includeTimestamp    whether to emit a {@code date} attribute in {@link Generated}
   * @param configure           callback that populates the class
   * @param originatingElements originating elements for incremental compilation
   */
  public static void writeJava(
    final Filer filer,
    final String pkg,
    final String name,
    final String author,
    final boolean includeTimestamp,
    final Consumer<ClassBuilder> configure,
    final Element... originatingElements
  ) {
    final SourceFile file = Forgery.file(
      pkg,
      source -> source.class_(name, type -> generatedClass(type, author, includeTimestamp, configure))
    );
    writeFile(filer, pkg, name, file, originatingElements);
  }

  /**
   * Writes a generated Java {@code record} source file using {@code processing}'s
   * filer and timestamp option.
   *
   * @param processing          the current processing context
   * @param pkg                 the package of the generated record
   * @param name                the simple name of the generated record
   * @param author              the generating module or tool name
   * @param configure           callback that populates the record
   * @param originatingElements originating elements for incremental compilation
   */
  public static void writeRecord(
    final Processing processing,
    final String pkg,
    final String name,
    final String author,
    final Consumer<RecordBuilder> configure,
    final Element... originatingElements
  ) {
    writeRecord(
      processing.filer(),
      pkg,
      name,
      author,
      Elements.includeTimestamps(processing),
      configure,
      originatingElements
    );
  }

  /**
   * Writes a generated Java {@code record} source file.
   *
   * @param filer               the file creator
   * @param pkg                 the package of the generated record
   * @param name                the simple name of the generated record
   * @param author              the generating module or tool name
   * @param configure           callback that populates the record
   * @param originatingElements originating elements for incremental compilation
   */
  public static void writeRecord(
    final Filer filer,
    final String pkg,
    final String name,
    final String author,
    final Consumer<RecordBuilder> configure,
    final Element... originatingElements
  ) {
    writeRecord(filer, pkg, name, author, false, configure, originatingElements);
  }

  /**
   * Writes a generated Java {@code record} source file with optional timestamp
   * emission.
   *
   * @param filer               the file creator
   * @param pkg                 the package of the generated record
   * @param name                the simple name of the generated record
   * @param author              the generating module or tool name
   * @param includeTimestamp    whether to emit a {@code date} attribute in {@link Generated}
   * @param configure           callback that populates the record
   * @param originatingElements originating elements for incremental compilation
   */
  public static void writeRecord(
    final Filer filer,
    final String pkg,
    final String name,
    final String author,
    final boolean includeTimestamp,
    final Consumer<RecordBuilder> configure,
    final Element... originatingElements
  ) {
    final SourceFile file = Forgery.file(pkg, source -> source.record_(name, type -> {
      type.public_();
      type.annotation(generated(author, includeTimestamp));
      configure.accept(type);
    }));
    writeFile(filer, pkg, name, file, originatingElements);
  }

  /**
   * Writes a generated Java {@code interface} source file using
   * {@code processing}'s filer and timestamp option.
   *
   * @param processing          the current processing context
   * @param pkg                 the package of the generated interface
   * @param name                the simple name of the generated interface
   * @param author              the generating module or tool name
   * @param configure           callback that populates the interface
   * @param originatingElements originating elements for incremental compilation
   */
  public static void writeInterface(
    final Processing processing,
    final String pkg,
    final String name,
    final String author,
    final Consumer<InterfaceBuilder> configure,
    final Element... originatingElements
  ) {
    writeInterface(
      processing.filer(),
      pkg,
      name,
      author,
      Elements.includeTimestamps(processing),
      configure,
      originatingElements
    );
  }

  /**
   * Writes a generated Java {@code interface} source file.
   *
   * @param filer               the file creator
   * @param pkg                 the package of the generated interface
   * @param name                the simple name of the generated interface
   * @param author              the generating module or tool name
   * @param configure           callback that populates the interface
   * @param originatingElements originating elements for incremental compilation
   */
  public static void writeInterface(
    final Filer filer,
    final String pkg,
    final String name,
    final String author,
    final Consumer<InterfaceBuilder> configure,
    final Element... originatingElements
  ) {
    writeInterface(filer, pkg, name, author, false, configure, originatingElements);
  }

  /**
   * Writes a generated Java {@code interface} source file with optional
   * timestamp emission.
   *
   * @param filer               the file creator
   * @param pkg                 the package of the generated interface
   * @param name                the simple name of the generated interface
   * @param author              the generating module or tool name
   * @param includeTimestamp    whether to emit a {@code date} attribute in {@link Generated}
   * @param configure           callback that populates the interface
   * @param originatingElements originating elements for incremental compilation
   */
  public static void writeInterface(
    final Filer filer,
    final String pkg,
    final String name,
    final String author,
    final boolean includeTimestamp,
    final Consumer<InterfaceBuilder> configure,
    final Element... originatingElements
  ) {
    final SourceFile file = Forgery.file(pkg, source -> source.interface_(name, type -> {
      type.public_();
      type.annotation(generated(author, includeTimestamp));
      configure.accept(type);
    }));
    writeFile(filer, pkg, name, file, originatingElements);
  }

  private static void writeFile(
    final Filer filer,
    final String pkg,
    final String name,
    final SourceFile file,
    final Element... originatingElements
  ) {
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
   * @param filer               the file creator
   * @param service             the service interface
   * @param implFqcn            the implementation's fully qualified name
   * @param originatingElements originating elements for incremental compilation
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
   * @param filer               the file creator
   * @param serviceName         the service's fully qualified name
   * @param implFqcn            the implementation's fully qualified name
   * @param originatingElements originating elements for incremental compilation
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
