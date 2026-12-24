package cc.asylum.iridium.serialization;

import cc.asylum.iridium.codegen.Generated;
import cc.asylum.iridium.core.annotation.Internal;
import cc.asylum.iridium.serialization.codegen.SerializationTargetModel;
import cc.asylum.iridium.serialization.processor.SerializationProcessor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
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

        import cc.asylum.iridium.serialization.Serializable;

        @Serializable(Serializable.Format.JSON)
        public record JsonOnly(int id) {
        }
        """);
    Files.writeString(source.resolve("XmlOnly.java"), """
        package app;

        import cc.asylum.iridium.serialization.Serializable;

        @Serializable(Serializable.Format.XML)
        public record XmlOnly(int id) {
        }
        """);
    Files.writeString(source.resolve("BothFormats.java"), """
        package app;

        import cc.asylum.iridium.serialization.Serializable;

        @Serializable({ Serializable.Format.JSON, Serializable.Format.XML })
        public record BothFormats(int id) {
        }
        """);
    Files.writeString(source.resolve("DefaultFormat.java"), """
        package app;

        import cc.asylum.iridium.serialization.Serializable;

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
      assertNotNull(Instant.parse(annotation.date()));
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

  private static String key(final SerializationTargetModel model) {
    return model.type().getQualifiedName() + "#" + model.format();
  }

  private static void compile(final Path source, final Path classes) throws Exception {
    final JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
    final DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
    final List<String> options = List.of(
        "-classpath", classpath(),
        "-d", classes.toString());

    try (StandardJavaFileManager files = compiler.getStandardFileManager(diagnostics, null, StandardCharsets.UTF_8)) {
      final Iterable<? extends JavaFileObject> units = files.getJavaFileObjects(
          source.resolve("JsonOnly.java").toFile(),
          source.resolve("XmlOnly.java").toFile(),
          source.resolve("BothFormats.java").toFile(),
          source.resolve("DefaultFormat.java").toFile());

      final JavaCompiler.CompilationTask task = compiler.getTask(null, files, diagnostics, options, null, units);
      task.setProcessors(List.of(new SerializationProcessor()));
      final boolean ok = task.call();
      assertTrue(ok, () -> diagnostics.getDiagnostics().toString());
    }
  }

  private static String classpath() throws Exception {
    final String separator = System.getProperty("path.separator");
    return location(SerializationTarget.class) + separator
        + location(SerializationType.class) + separator
        + location(Internal.class) + separator
        + location(cc.asylum.iridium.codegen.Generated.class);
  }

  private static String location(final Class<?> type) throws Exception {
    return Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
  }
}
