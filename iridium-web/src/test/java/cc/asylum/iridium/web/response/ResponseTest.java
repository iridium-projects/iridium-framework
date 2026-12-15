package cc.asylum.iridium.web.response;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ResponseTest {

  @Test
  void factoriesExposeStatusHeadersAndBody() {
    final Response<String> ok = Response.ok("payload");
    assertEquals(200, ok.status());
    assertEquals("payload", ok.body());
    assertEquals(ResponseType.TEXT, ok.responseType());
    assertTrue(ok.headers().isEmpty());

    final Response<Integer> built = Response.status(201)
      .header("X-Id", "7")
      .body(7);
    assertEquals(201, built.status());
    assertEquals(7, built.body());
    assertEquals(ResponseType.JSON, built.responseType());
    assertEquals("7", built.headers().get("X-Id"));
    assertThrows(UnsupportedOperationException.class, () -> built.headers().put("A", "B"));

    assertEquals(404, Response.notFound().build().status());
    assertEquals(400, Response.badRequest().build().status());
    assertEquals(204, Response.noContent().build().status());
    assertNull(Response.noContent().build().body());

    final Response<?> created = Response.created("/users/1").body("made");
    assertEquals(201, created.status());
    assertEquals("/users/1", created.headers().get("Location"));
    assertEquals("made", created.body());
  }

  @Test
  void infersResponseTypeFromBody() {
    assertEquals(ResponseType.BYTES, Response.ok(new byte[] {1}).responseType());
    assertEquals(ResponseType.TEXT, Response.ok("text").responseType());
    assertEquals(ResponseType.JSON, Response.ok(Map.of("n", 1)).responseType());
    assertEquals(ResponseType.BYTES, Response.ok().build().responseType());
  }

  @Test
  void explicitResponseTypeWins() {
    final Response<?> xml = Response.ok()
      .responseType(ResponseType.XML)
      .body("payload");

    assertEquals(ResponseType.XML, xml.responseType());

    final Response<?> json = Response.ok("payload", ResponseType.JSON);
    assertEquals(ResponseType.JSON, json.responseType());
  }

  @Test
  void withResponseTypeKeepsStatusHeadersAndBody() {
    final Response<?> json = Response.status(201).header("X-Id", "7").body(Map.of("n", 1));
    final Response<?> xml = json.withResponseType(ResponseType.XML);

    assertEquals(201, xml.status());
    assertEquals("7", xml.headers().get("X-Id"));
    assertEquals(Map.of("n", 1), xml.body());
    assertEquals(ResponseType.XML, xml.responseType());
    assertEquals(ResponseType.JSON, json.responseType());
    assertThrows(NullPointerException.class, () -> json.withResponseType(null));
  }

  @Test
  void nullHeaderRejected() {
    final Response.BodyBuilder builder = Response.ok();
    assertThrows(IllegalArgumentException.class, () -> builder.header(null, "v"));
    assertThrows(IllegalArgumentException.class, () -> builder.header("N", null));
    assertThrows(IllegalArgumentException.class, () -> builder.responseType(null));
  }

  @Test
  void chainedHeadersOverwrite() {
    final Response<?> response = Response.status(202).header("A", "1").header("A", "2").build();
    assertEquals(Map.of("A", "2"), response.headers());
  }
}
