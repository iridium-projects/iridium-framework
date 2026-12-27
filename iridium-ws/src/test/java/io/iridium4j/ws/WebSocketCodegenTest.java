package io.iridium4j.ws;

import io.iridium4j.codegen.Generated;
import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.processor.WebSocketProcessor;
import io.iridium4j.session.WebSocketHandshake;
import io.iridium4j.session.WebSocketSession;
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
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class WebSocketCodegenTest {

  @Test
  void generatesARegistrarForControllerMethodsAndInjectsHandshake(@TempDir final Path root) throws Exception {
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

        import io.iridium4j.WSController;
        import io.iridium4j.annotation.OnClose;
        import io.iridium4j.annotation.OnError;
        import io.iridium4j.annotation.OnMessage;
        import io.iridium4j.annotation.OnOpen;
        import io.iridium4j.annotation.SendTo;
        import io.iridium4j.session.WebSocketHandshake;
        import io.iridium4j.session.WebSocketSession;

        @WSController("/chat")
        public final class Chat {
          public String seenOrigin;

          @OnOpen
          public void open(final WebSocketSession session, final WebSocketHandshake handshake) {
            this.seenOrigin = handshake.origin();
          }

          @OnMessage(Hello.class)
          @SendTo("/chat")
          public Reply hello(final Hello message, final WebSocketSession session) {
            return new Reply(message.text());
          }

          @OnMessage
          public void bye(@io.iridium4j.annotation.OnMessage(Hello.class) final Hello message) {
          }

          @OnClose
          public void close(final WebSocketSession session, final int status, final String reason) {
          }

          @OnError
          public void error(final WebSocketSession session, final Throwable error) {
          }
        }
        """);

    final Path classes = Files.createDirectories(root.resolve("classes"));
    compile(source, classes);

    final Path serviceFile = classes.resolve("META-INF/services/io.iridium4j.ws.WebSocketRegistrar");
    assertTrue(Files.exists(serviceFile), "generated WebSocketRegistrar service file is missing");
    final String registrarFqcn = Files.readString(serviceFile, StandardCharsets.UTF_8).trim();
    final Path registrar = classes.resolve(registrarFqcn.replace('.', '/') + ".class");
    assertTrue(Files.exists(registrar), "generated registrar class is missing: " + registrarFqcn);

    try (URLClassLoader loader = new URLClassLoader(
      new URL[] { classes.toUri().toURL() }, getClass().getClassLoader())) {
      final Class<?> generated = loader.loadClass(registrarFqcn);
      final Generated annotation = generated.getAnnotation(Generated.class);
      assertNotNull(annotation);
      assertEquals("iridium-ws", annotation.author());
      assertNotNull(Instant.parse(annotation.date()));
      assertTrue(WebSocketRegistrar.class.isAssignableFrom(generated));

      final WebSocketRegistrar instance = (WebSocketRegistrar) generated.getDeclaredConstructor().newInstance();
      assertNotNull(instance);

      final Class<?> chatClass = loader.loadClass("app.Chat");
      final Object chat = chatClass.getDeclaredConstructor().newInstance();
      final BeanPool pool = BeanPool.create();
      pool.put("chat", chat);

      final WebSocketRouter router = new WebSocketRouter();
      instance.register(router, pool);

      final WebSocketHandshake handshake = WebSocketHandshake.of(
        "/chat",
        Map.of("Origin", List.of("https://app.example.com")),
        null
      );
      final RecordingConnection conn = new RecordingConnection("1", "/chat", null, handshake);
      final WebSocketSession session = new WebSocketSession(conn).codec(new TestCodec());
      router.onOpen(session);

      assertEquals("https://app.example.com", chatClass.getField("seenOrigin").get(chat));
    }
  }

  private static void compile(final Path source, final Path classes) {
    final JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
    final DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
    final List<String> options = List.of(
      "-classpath", System.getProperty("java.class.path"),
      "-d", classes.toString()
    );

    try (StandardJavaFileManager files = compiler.getStandardFileManager(
      diagnostics, null, StandardCharsets.UTF_8)) {
      final Iterable<? extends JavaFileObject> units = files.getJavaFileObjects(
        source.resolve("Hello.java").toFile(),
        source.resolve("Reply.java").toFile(),
        source.resolve("Chat.java").toFile()
      );

      final JavaCompiler.CompilationTask task = compiler.getTask(
        null, files, diagnostics, options, null, units
      );
      task.setProcessors(List.of(new WebSocketProcessor()));

      final boolean ok = task.call();
      assertTrue(ok, () -> diagnostics.getDiagnostics().toString());
    } catch (final Exception failure) {
      throw new AssertionError(failure);
    }
  }
}
