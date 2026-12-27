package io.iridium4j.web.http;

import io.iridium4j.web.webserver.WebServer;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

final class HttpClientsTest {

  @Test
  void exchangeDelegatesToLoadedServer() {
    final WebServer server = mock(WebServer.class);
    final byte[] body = {1};
    final byte[] response = {2};
    when(server.exchange("http://localhost", "POST", "/v1", "application/json", body)).thenReturn(response);
    final Map<String, List<String>> headers = Map.of("Authorization", List.of("Bearer tok"));
    when(server.exchange("http://localhost", "POST", "/v1", headers, "application/json", body)).thenReturn(response);

    try (MockedStatic<WebServer> loaded = mockStatic(WebServer.class)) {
      loaded.when(WebServer::load).thenReturn(server);
      assertSame(response, HttpClients.exchange("http://localhost", "POST", "/v1", "application/json", body));
      assertSame(response, HttpClients.exchange("http://localhost", "POST", "/v1", headers, "application/json", body));
    }

    verify(server).exchange("http://localhost", "POST", "/v1", "application/json", body);
    verify(server).exchange("http://localhost", "POST", "/v1", headers, "application/json", body);
  }

  @Test
  void bytesJsonAndText() {
    assertNull(HttpClients.bytes(null));
    assertNull(HttpClients.bytes(Optional.empty()));
    final byte[] raw = {9, 8};
    assertSame(raw, HttpClients.bytes(raw));
    assertSame(raw, HttpClients.bytes(Optional.of(raw)));
    assertArrayEquals("{\"n\":1}".getBytes(StandardCharsets.UTF_8), HttpClients.bytes(Map.of("n", 1)));

    assertNull(HttpClients.json(null, String.class));
    assertNull(HttpClients.json(new byte[0], String.class));
    assertEquals("hi", HttpClients.json("\"hi\"".getBytes(StandardCharsets.UTF_8), String.class));
    assertEquals("hi", HttpClients.text("hi".getBytes(StandardCharsets.UTF_8)));
    assertNull(HttpClients.text(null));
  }

  @Test
  void pathSegmentEncodesAndRejectsTraversal() {
    assertEquals("abc-123._~", HttpClients.pathSegment("abc-123._~"));
    assertEquals("bob%20smith", HttpClients.pathSegment("bob smith"));
    assertEquals("a%2Fb", HttpClients.pathSegment("a/b"));
    assertEquals("..%2Fadmin", HttpClients.pathSegment("../admin"));
    assertEquals("a%3Fb%3D1%23c", HttpClients.pathSegment("a?b=1#c"));
    assertEquals("Ren%C3%A9", HttpClients.pathSegment("René"));
    assertEquals("42", HttpClients.pathSegment(Optional.of(42)));

    assertThrows(IllegalArgumentException.class, () -> HttpClients.pathSegment(null));
    assertThrows(IllegalArgumentException.class, () -> HttpClients.pathSegment(Optional.empty()));
    assertThrows(IllegalArgumentException.class, () -> HttpClients.pathSegment(""));
    assertThrows(IllegalArgumentException.class, () -> HttpClients.pathSegment("."));
    assertThrows(IllegalArgumentException.class, () -> HttpClients.pathSegment(".."));
  }

  @Test
  void queryEncodesOmitsOptionalsAndContentTypeFallsBack() {
    assertEquals("", HttpClients.query(null));
    assertEquals("", HttpClients.query(Optional.empty()));
    assertEquals("a+b", HttpClients.query("a b"));
    assertEquals("a+b", HttpClients.query(Optional.of("a b")));
    assertEquals("7", HttpClients.query(7));

    assertEquals(
      "/items?q=a+b&tag=x&tag=y",
      HttpClients.withQuery("/items", "q", Optional.of("a b"), "missing", Optional.empty(), "nil", null, "tag", List.of("x", "y"))
    );
    assertEquals("/items", HttpClients.withQuery("/items", "missing", Optional.empty(), "nil", null));
    assertEquals("/items?fixed=1&q=hi", HttpClients.withQuery("/items?fixed=1", "q", "hi"));

    assertEquals("text/custom", HttpClients.contentTypeOf("text/custom", "ignored"));
    assertNull(HttpClients.contentTypeOf("  ", null));
    assertNull(HttpClients.contentTypeOf(null, null));
    assertNull(HttpClients.contentTypeOf(null, Optional.empty()));
    assertEquals("application/octet-stream", HttpClients.contentTypeOf("", new byte[] {1}));
    assertEquals("text/plain; charset=utf-8", HttpClients.contentTypeOf(null, "text"));
    assertEquals("application/json", HttpClients.contentTypeOf("", Map.of("a", 1)));
  }

  @Test
  void headersAndCookiesValidateAndOmitOptionals() {
    final Map<String, List<String>> map = HttpClients.newHeaders();
    HttpClients.addHeader(map, "Authorization", Optional.of("Bearer tok"));
    HttpClients.addHeader(map, "X-Optional", Optional.empty());
    HttpClients.addHeader(map, "X-Null", null);
    HttpClients.addCookie(map, "sid", "abc");
    HttpClients.addCookie(map, "theme", Optional.of("dark"));
    HttpClients.addCookie(map, "absent", Optional.empty());

    assertEquals(
      Map.of(
        "Authorization", List.of("Bearer tok"),
        "Cookie", List.of("sid=abc; theme=dark")
      ),
      map
    );

    assertEquals(Map.of("X-A", List.of("1")), HttpClients.headers("X-A", "1", "X-B", Optional.empty()));

    assertThrows(IllegalArgumentException.class, () -> HttpClients.addHeader(map, "Bad Name", "1"));
    assertThrows(IllegalArgumentException.class, () -> HttpClients.addHeader(map, "X-Bad", "v\r\nEvil: 1"));
    assertThrows(IllegalArgumentException.class, () -> HttpClients.addCookie(map, "bad;name", "1"));
    assertThrows(IllegalArgumentException.class, () -> HttpClients.addCookie(map, "sid", "a; evil=1"));
    assertThrows(IllegalArgumentException.class, () -> HttpClients.addCookie(map, "sid", "a\r\nb"));
  }
}
