package io.iridium4j.serialization;

import io.iridium4j.codegen.Generated;
import io.iridium4j.codegen.test.CompilationResult;
import io.iridium4j.codegen.test.CompilationTester;
import io.iridium4j.codegen.test.SourceFile;
import io.iridium4j.core.annotation.Internal;
import io.iridium4j.serialization.codegen.SerializationTargetModel;
import io.iridium4j.serialization.processor.SerializationProcessor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class SerializationCodegenTest {

  @BeforeEach
  void clearContributors() {
    RecordingContributor.MODELS.clear();
  }

  @Test
  void generatesOneWrapperPerSelectedFormat(@TempDir final Path root) throws Exception {
    final Path source = Files.createDirectories(root.resolve("src/app"));
    Files.writeString(source.resolve("JsonOnly.java"), """
        package app;

        import io.iridium4j.serialization.Serializable;

        @Serializable(Serializable.Format.JSON)
        public record JsonOnly(int id) {
        }
        """);
    Files.writeString(source.resolve("XmlOnly.java"), """
        package app;

        import io.iridium4j.serialization.Serializable;

        @Serializable(Serializable.Format.XML)
        public record XmlOnly(int id) {
        }
        """);
    Files.writeString(source.resolve("BothFormats.java"), """
        package app;

        import io.iridium4j.serialization.Serializable;

        @Serializable({ Serializable.Format.JSON, Serializable.Format.XML })
        public record BothFormats(int id) {
        }
        """);
    Files.writeString(source.resolve("DefaultFormat.java"), """
        package app;

        import io.iridium4j.serialization.Serializable;

        @Serializable
        public record DefaultFormat(int id) {
        }
        """);

    final Path classes = Files.createDirectories(root.resolve("classes"));
    compile(source, classes);

    assertTrue(Files.exists(classes.resolve("app/gen/serialization/json/JsonOnlyJsonSerializationTarget.class")));
    assertFalse(Files.exists(classes.resolve("app/gen/serialization/xml/JsonOnlyXmlSerializationTarget.class")));
    assertTrue(Files.exists(classes.resolve("app/gen/serialization/xml/XmlOnlyXmlSerializationTarget.class")));
    assertFalse(Files.exists(classes.resolve("app/gen/serialization/json/XmlOnlyJsonSerializationTarget.class")));
    assertTrue(Files.exists(classes.resolve("app/gen/serialization/json/BothFormatsJsonSerializationTarget.class")));
    assertTrue(Files.exists(classes.resolve("app/gen/serialization/xml/BothFormatsXmlSerializationTarget.class")));
    assertTrue(Files.exists(classes.resolve("app/gen/serialization/json/DefaultFormatJsonSerializationTarget.class")));
    assertFalse(Files.exists(classes.resolve("app/gen/serialization/xml/DefaultFormatXmlSerializationTarget.class")));

    try (URLClassLoader loader = new URLClassLoader(new URL[]{classes.toUri().toURL()}, getClass().getClassLoader())) {
      final Class<?> jsonOnly = loader.loadClass("app.JsonOnly");
      final Class<?> jsonWrapper = loader.loadClass("app.gen.serialization.json.JsonOnlyJsonSerializationTarget");
      final Generated annotation = jsonWrapper.getAnnotation(Generated.class);
      assertNotNull(annotation);
      assertEquals("iridium-serialization", annotation.author());
      assertEquals("", annotation.date());
      final Object value = jsonOnly.getConstructor(int.class).newInstance(7);
      @SuppressWarnings("unchecked")
      final SerializationTarget<Object> target = (SerializationTarget<Object>) jsonWrapper
          .getConstructor(jsonOnly)
          .newInstance(value);

      assertEquals(value, target.value());
      assertEquals(jsonOnly, target.type());
      assertEquals(Serializable.Format.JSON, target.format());

      @SuppressWarnings("unchecked")
      final SerializationType<Object> token = (SerializationType<Object>) jsonWrapper.getField("TYPE").get(null);
      assertNotNull(token);
      assertEquals(jsonOnly, token.type());
      assertEquals(Serializable.Format.JSON, token.format());
      final SerializationTarget<Object> wrapped = token.wrap(value);
      assertEquals(value, wrapped.value());
      assertEquals(Serializable.Format.JSON, wrapped.format());

      final Class<?> xmlWrapper = loader.loadClass("app.gen.serialization.xml.BothFormatsXmlSerializationTarget");
      final Class<?> both = loader.loadClass("app.BothFormats");
      @SuppressWarnings("unchecked")
      final SerializationTarget<Object> xml = (SerializationTarget<Object>) xmlWrapper
          .getConstructor(both)
          .newInstance(both.getConstructor(int.class).newInstance(1));
      assertEquals(Serializable.Format.XML, xml.format());
    }

    final Set<String> seen = RecordingContributor.MODELS.stream()
        .map(SerializationCodegenTest::key)
        .collect(Collectors.toSet());

    assertEquals(Set.of(
        "app.JsonOnly#JSON",
        "app.XmlOnly#XML",
        "app.BothFormats#JSON",
        "app.BothFormats#XML",
        "app.DefaultFormat#JSON"
    ), seen);

    final SerializationTargetModel jsonOnly = RecordingContributor.MODELS.stream()
        .filter(model -> model.type().getQualifiedName().contentEquals("app.JsonOnly"))
        .findFirst()
        .orElseThrow();
    assertEquals("app.gen.serialization.json", jsonOnly.targetPackage());
    assertEquals("JsonOnlyJsonSerializationTarget", jsonOnly.targetClass());
  }

  @Test
  void disambiguatesNestedAndSameSimpleNameSerializableTypes(@TempDir final Path root) throws Exception {
    final Path alpha = Files.createDirectories(root.resolve("src/app/alpha"));
    final Path beta = Files.createDirectories(root.resolve("src/app/beta"));
    final Path alphaUser = alpha.resolve("User.java");
    final Path betaUser = beta.resolve("User.java");
    final Path outer = alpha.resolve("Outer.java");

    Files.writeString(alphaUser, """
        package app.alpha;

        import io.iridium4j.serialization.Serializable;

        @Serializable
        public record User(String name) {
        }
        """);
    Files.writeString(betaUser, """
        package app.beta;

        import io.iridium4j.serialization.Serializable;

        @Serializable
        public record User(int id) {
        }
        """);
    Files.writeString(outer, """
        package app.alpha;

        import io.iridium4j.serialization.Serializable;

        public final class Outer {
          @Serializable
          public record User(boolean active) {
          }
        }
        """);

    final Path classes = Files.createDirectories(root.resolve("classes"));
    final DiagnosticCollector<JavaFileObject> diagnostics = compileFiles(
      classes,
      alphaUser.toFile(),
      betaUser.toFile(),
      outer.toFile()
    );
    assertTrue(
      diagnostics.getDiagnostics().stream().noneMatch(d -> d.getKind() == Diagnostic.Kind.ERROR),
      () -> diagnostics.getDiagnostics().toString()
    );

    assertTrue(Files.exists(classes.resolve("app/alpha/gen/serialization/json/UserJsonSerializationTarget.class")));
    assertTrue(Files.exists(classes.resolve("app/beta/gen/serialization/json/UserJsonSerializationTarget.class")));
    assertTrue(Files.exists(classes.resolve("app/alpha/gen/serialization/json/Outer_UserJsonSerializationTarget.class")));

    try (URLClassLoader loader = new URLClassLoader(new URL[]{classes.toUri().toURL()}, this.getClass().getClassLoader())) {
      final Class<?> nestedType = loader.loadClass("app.alpha.Outer$User");
      final Class<?> nestedWrapper = loader.loadClass("app.alpha.gen.serialization.json.Outer_UserJsonSerializationTarget");
      final Object value = nestedType.getConstructor(boolean.class).newInstance(true);
      @SuppressWarnings("unchecked")
      final SerializationTarget<Object> target = (SerializationTarget<Object>) nestedWrapper
        .getConstructor(nestedType)
        .newInstance(value);
      assertEquals(value, target.value());
      assertEquals(nestedType, target.type());
    }
  }

  @Test
  void rejectsNonPublicEnclosingTypeForNestedSerializable(@TempDir final Path root) throws Exception {
    final Path pkg = Files.createDirectories(root.resolve("src/app"));
    final Path hiddenOuter = pkg.resolve("HiddenOuter.java");
    Files.writeString(hiddenOuter, """
        package app;

        import io.iridium4j.serialization.Serializable;

        final class HiddenOuter {
          @Serializable
          public record Secret(String value) {
          }
        }
        """);

    final Path classes = Files.createDirectories(root.resolve("classes"));
    final DiagnosticCollector<JavaFileObject> diagnostics = compileFiles(classes, hiddenOuter.toFile());
    assertTrue(
      diagnostics.getDiagnostics().stream()
        .filter(d -> d.getKind() == Diagnostic.Kind.ERROR)
        .anyMatch(d -> d.getMessage(Locale.ROOT).contains("@Serializable types and their enclosing types must be public")),
      () -> diagnostics.getDiagnostics().toString()
    );
  }

  @Test
  void supportsComposedSerializableStereotypeWithAliasFor() {
    try (final CompilationResult result = CompilationTester.compile(
      new SerializationProcessor(),
      SourceFile.of("app.ApiPayload", """
        package app;
        import io.iridium4j.codegen.AliasFor;
        import io.iridium4j.serialization.Serializable;
        import java.lang.annotation.*;
        @Target(ElementType.TYPE)
        @Retention(RetentionPolicy.RUNTIME)
        @Serializable
        public @interface ApiPayload {
          @AliasFor(annotation = Serializable.class, attribute = "value")
          Serializable.Format[] formats() default { Serializable.Format.JSON };
        }
        """),
      SourceFile.of("app.InvoiceDto", """
        package app;
        import io.iridium4j.serialization.Serializable;
        @ApiPayload(formats = { Serializable.Format.JSON, Serializable.Format.XML })
        public record InvoiceDto(String code) {}
        """)
    )) {
      result.assertSucceeded();
      assertTrue(result.findGeneratedSource("InvoiceDtoJsonSerializationTarget").isPresent());
      assertTrue(result.findGeneratedSource("InvoiceDtoXmlSerializationTarget").isPresent());
    }
  }

  private static String key(final SerializationTargetModel model) {
    return model.type().getQualifiedName() + "#" + model.format();
  }

  private static void compile(final Path source, final Path classes) throws Exception {
    final DiagnosticCollector<JavaFileObject> diagnostics = compileFiles(
      classes,
      source.resolve("JsonOnly.java").toFile(),
      source.resolve("XmlOnly.java").toFile(),
      source.resolve("BothFormats.java").toFile(),
      source.resolve("DefaultFormat.java").toFile()
    );
    assertTrue(
      diagnostics.getDiagnostics().stream().noneMatch(d -> d.getKind() == Diagnostic.Kind.ERROR),
      () -> diagnostics.getDiagnostics().toString()
    );
  }

  private static DiagnosticCollector<JavaFileObject> compileFiles(
    final Path classes,
    final File... sourceFiles
  ) throws Exception {
    final JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
    final DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
    final List<String> options = List.of(
      "-classpath", classpath(),
      "-d", classes.toString()
    );

    try (StandardJavaFileManager files = compiler.getStandardFileManager(diagnostics, null, StandardCharsets.UTF_8)) {
      final Iterable<? extends JavaFileObject> units = files.getJavaFileObjects(sourceFiles);
      final JavaCompiler.CompilationTask task = compiler.getTask(null, files, diagnostics, options, null, units);
      task.setProcessors(List.of(new SerializationProcessor()));
      task.call();
      return diagnostics;
    }
  }

  private static String classpath() throws Exception {
    final String separator = System.getProperty("path.separator");
    return location(SerializationTarget.class) + separator
        + location(SerializationType.class) + separator
        + location(Internal.class) + separator
        + location(io.iridium4j.codegen.Generated.class);
  }

  private static String location(final Class<?> type) throws Exception {
    return Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
  }
}
