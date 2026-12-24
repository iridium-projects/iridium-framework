package cc.asylum.iridium.ws;

import cc.asylum.iridium.codegen.Generated;
import cc.asylum.iridium.processor.WebSocketProcessor;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class WebSocketCodegenTest {

  @Test
  void generatesARegistrarForControllerMethods(@TempDir final Path root) throws Exception {
    final Path source = Files.createDirectories(root.resolve("src/app"));
    Files.writeString(source.resolve("Hello.java"), """
        package app;

        public record Hello(String text) {
        }
        """);
    Files.writeString(source.resolve("Reply.java"), """
        package app;

        public record Reply(String text) {
        }
        """);
    Files.writeString(source.resolve("Chat.java"), """
        package app;

        import cc.asylum.iridium.WSController;
        import cc.asylum.iridium.annotation.OnClose;
        import cc.asylum.iridium.annotation.OnError;
        import cc.asylum.iridium.annotation.OnMessage;
        import cc.asylum.iridium.annotation.OnOpen;
        import cc.asylum.iridium.annotation.SendTo;
        import cc.asylum.iridium.session.WebSocketSession;

        @WSController("/chat")
        public final class Chat {
          @OnOpen
          public void open(WebSocketSession session) {
          }

          @OnMessage(Hello.class)
          @SendTo("/chat")
          public Reply hello(Hello message, WebSocketSession session) {
            return new Reply(message.text());
          }

          @OnMessage
          public void bye(@cc.asylum.iridium.annotation.OnMessage(Hello.class) Hello message) {
          }

          @OnClose
          public void close(WebSocketSession session, int status, String reason) {
          }

          @OnError
          public void error(WebSocketSession session, Throwable error) {
          }
        }
        """);

    final Path classes = Files.createDirectories(root.resolve("classes"));
    compile(source, classes);

    final Path registrar = classes.resolve("app/gen/ws/WebSocketRegistrarGenerated.class");
    assertTrue(Files.exists(registrar), "generated registrar is missing");

    try (URLClassLoader loader = new URLClassLoader(
        new URL[] { classes.toUri().toURL() }, getClass().getClassLoader())) {
      final Class<?> generated = loader.loadClass("app.gen.ws.WebSocketRegistrarGenerated");
      final Generated annotation = generated.getAnnotation(Generated.class);
      assertNotNull(annotation);
      assertEquals("iridium-ws", annotation.author());
      assertNotNull(Instant.parse(annotation.date()));
      assertTrue(WebSocketRegistrar.class.isAssignableFrom(generated));
      assertNotNull(generated.getDeclaredConstructor().newInstance());
    }
  }

  private static void compile(final Path source, final Path classes) {
    final JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
    final DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
    final List<String> options = List.of(
        "-classpath", System.getProperty("java.class.path"),
        "-d", classes.toString());

    try (StandardJavaFileManager files = compiler.getStandardFileManager(
        diagnostics, null, StandardCharsets.UTF_8)) {
      final Iterable<? extends JavaFileObject> units = files.getJavaFileObjects(
          source.resolve("Hello.java").toFile(),
          source.resolve("Reply.java").toFile(),
          source.resolve("Chat.java").toFile());

      final JavaCompiler.CompilationTask task = compiler.getTask(
          null, files, diagnostics, options, null, units);
      task.setProcessors(List.of(new WebSocketProcessor()));

      final boolean ok = task.call();
      assertTrue(ok, () -> diagnostics.getDiagnostics().toString());
    } catch (final Exception failure) {
      throw new AssertionError(failure);
    }
  }
}
