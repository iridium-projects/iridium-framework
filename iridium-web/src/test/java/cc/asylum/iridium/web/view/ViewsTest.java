package cc.asylum.iridium.web.view;

import cc.asylum.iridium.core.bean.BeanPool;
import cc.asylum.iridium.web.response.Response;
import cc.asylum.iridium.web.response.ResponseType;
import cc.asylum.iridium.web.response.ResponseWriter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ViewsTest {

  @Test
  void discoversDirectoryViewsAutomatically() {
    final Views views = new Views();

    assertTrue(views.names().containsAll(Set.of("home", "admin/dashboard")));
    assertTrue(views.exists("home"));
    assertTrue(views.exists("/home/"));
    assertTrue(views.exists("admin/dashboard"));
    assertFalse(views.exists("missing"));

    assertTrue(views.load("home").contains("<h1>Home</h1>"));
    assertTrue(views.load(View.of("admin/dashboard")).contains("<h1>Admin Dashboard</h1>"));
    assertEquals("views/home/index.html", View.of("/home/").resourcePath());
  }

  @Test
  void discoversViewsInsideJarResources(@TempDir final Path tempDir) throws IOException {
    final Path jarPath = tempDir.resolve("views.jar");
    try (final JarOutputStream jar = new JarOutputStream(Files.newOutputStream(jarPath))) {
      jar.putNextEntry(new JarEntry("pages/"));
      jar.closeEntry();
      jar.putNextEntry(new JarEntry("pages/landing/index.html"));
      jar.write("<h1>Landing</h1>".getBytes(StandardCharsets.UTF_8));
      jar.closeEntry();
      jar.putNextEntry(new JarEntry("pages/docs/api/index.html"));
      jar.write("<h1>API Docs</h1>".getBytes(StandardCharsets.UTF_8));
      jar.closeEntry();
    }

    try (final URLClassLoader loader = new URLClassLoader(new URL[] {jarPath.toUri().toURL()}, null)) {
      final Views views = Views.of("pages", loader);

      assertEquals(Set.of("landing", "docs/api"), views.names());
      assertEquals("<h1>Landing</h1>", views.load("landing"));
      assertEquals("<h1>API Docs</h1>", views.load("docs/api"));
    }
  }

  @Test
  void throwsOnMissingOrInvalidViewNames() {
    final Views views = new Views();

    final ViewNotFoundException missing = assertThrows(ViewNotFoundException.class, () -> views.load("does-not-exist"));
    assertEquals("does-not-exist", missing.viewName());
    assertThrows(ViewNotFoundException.class, () -> views.get("does-not-exist"));

    assertThrows(IllegalArgumentException.class, () -> View.of(null));
    assertThrows(IllegalArgumentException.class, () -> View.of("   "));
    assertThrows(IllegalArgumentException.class, () -> View.of("/"));
    assertThrows(IllegalArgumentException.class, () -> View.of("../secret"));
    assertThrows(IllegalArgumentException.class, () -> View.of("admin/../secret"));
    assertThrows(IllegalArgumentException.class, () -> View.of("admin//dashboard"));
    assertThrows(IllegalArgumentException.class, () -> View.of("admin\\dashboard"));
  }

  @Test
  void responseAndWriterRenderViewAsHtml() {
    final Response<View> viewResponse = Response.view("home");
    assertEquals(200, viewResponse.status());
    assertEquals(ResponseType.HTML, viewResponse.responseType());
    assertEquals(View.of("home"), viewResponse.body());

    final ResponseWriter writer = new ResponseWriter(new Views());
    assertEquals("text/html; charset=utf-8", writer.contentType(viewResponse));

    final byte[] body = writer.writeBody(viewResponse).unwrap();
    assertTrue(new String(body, StandardCharsets.UTF_8).contains("<h1>Home</h1>"));

    final Response<String> rawHtml = Response.html("<p>Hi</p>");
    assertEquals(ResponseType.HTML, rawHtml.responseType());
    assertEquals("text/html; charset=utf-8", writer.contentType(rawHtml));
    assertEquals("<p>Hi</p>", new String(writer.writeBody(rawHtml).unwrap(), StandardCharsets.UTF_8));
  }

  @Test
  void preCachesViewsAtStartupAndReusesCachedBytes() {
    BeanPool.initialize();
    final Views views = BeanPool.instance().get(Views.class);

    assertSame(views, Views.current());
    assertTrue(views.names().containsAll(Set.of("home", "admin/dashboard")));
    assertSame(views.loadBytes("home"), views.loadBytes("home"));
  }
}
