package io.iridium4j.web.response;

import org.junit.jupiter.api.Test;

import java.util.List;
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
    assertTrue(ok.headerMap().isEmpty());
    assertNull(ok.header("X-Missing"));
    assertEquals(List.of(), ok.headers("X-Missing"));

    final Response<Integer> built = Response.status(201)
      .header("X-Id", "7")
      .body(7);
    assertEquals(201, built.status());
    assertEquals(7, built.body());
    assertEquals(ResponseType.JSON, built.responseType());
    assertEquals("7", built.headers().get("X-Id"));
    assertEquals("7", built.header("x-id"));
    assertEquals(List.of("7"), built.headers("x-id"));
    assertThrows(UnsupportedOperationException.class, () -> built.headers().put("A", "B"));
    assertThrows(UnsupportedOperationException.class, () -> built.headerMap().put("A", List.of("B")));

    assertEquals(404, Response.notFound().build().status());
    assertEquals(400, Response.badRequest().build().status());
    assertEquals(415, Response.unsupportedMediaType().build().status());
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
    final Response<?> json = Response.status(201)
      .header("X-Id", "7")
      .cookie("a=1")
      .cookie("b=2")
      .body(Map.of("n", 1));
    final Response<?> xml = json.withResponseType(ResponseType.XML);

    assertEquals(201, xml.status());
    assertEquals("7", xml.headers().get("X-Id"));
    assertEquals(List.of("a=1", "b=2"), xml.headers("Set-Cookie"));
    assertEquals(Map.of("n", 1), xml.body());
    assertEquals(ResponseType.XML, xml.responseType());
    assertEquals(ResponseType.JSON, json.responseType());
    assertThrows(NullPointerException.class, () -> json.withResponseType(null));
  }

  @Test
  void nullAndInvalidHeadersRejected() {
    final Response.BodyBuilder builder = Response.ok();
    assertThrows(IllegalArgumentException.class, () -> builder.header(null, "v"));
    assertThrows(IllegalArgumentException.class, () -> builder.header("", "v"));
    assertThrows(IllegalArgumentException.class, () -> builder.header("N", null));
    assertThrows(IllegalArgumentException.class, () -> builder.header("Bad\r\nName", "v"));
    assertThrows(IllegalArgumentException.class, () -> builder.header("Bad Name", "v"));
    assertThrows(IllegalArgumentException.class, () -> builder.header("X-Test", "val\r\nInjected: 1"));
    assertThrows(IllegalArgumentException.class, () -> builder.header("X-Test", "val\nInjected: 1"));
    assertThrows(IllegalArgumentException.class, () -> builder.header("X-Test", "val\0"));
    assertThrows(IllegalArgumentException.class, () -> builder.header("X-Test", "emoji-\u2603"));
    assertThrows(IllegalArgumentException.class, () -> builder.addHeader("X-Test", "bad\r\n"));
    assertThrows(IllegalArgumentException.class, () -> builder.cookie("a=1\r\nSet-Cookie: b=2"));
    assertThrows(IllegalArgumentException.class, () -> builder.headers(null));
    assertThrows(IllegalArgumentException.class, () -> builder.responseType(null));
    assertThrows(IllegalArgumentException.class, () -> Response.created("/ok\r\nEvil: 1"));

    final Response<?> ok = Response.ok("body");
    assertThrows(IllegalArgumentException.class, () -> ok.withHeader("X-Bad", "a\r\nb"));
    assertThrows(IllegalArgumentException.class, () -> ok.withAddedHeader("X-Bad", "a\nb"));
  }

  @Test
  void chainedHeadersOverwriteExceptSetCookieAndMultiValueApis() {
    final Response<?> overwritten = Response.status(202).header("A", "1").header("A", "2").build();
    assertEquals(Map.of("A", "2"), overwritten.headers());
    assertEquals(List.of("2"), overwritten.headers("a"));

    final Response<?> caseDedup = Response.ok().header("X-Trace", "1").header("x-trace", "2").build();
    assertEquals(1, caseDedup.headerMap().size());
    assertEquals("2", caseDedup.header("X-Trace"));
    assertEquals(List.of("2"), caseDedup.headers("X-Trace"));

    final Response<?> cookiesViaHeader = Response.ok()
      .header("Set-Cookie", "sid=1; Path=/")
      .header("set-cookie", "csrf=2; Path=/")
      .build();
    assertEquals(List.of("sid=1; Path=/", "csrf=2; Path=/"), cookiesViaHeader.headers("Set-Cookie"));
    assertEquals("sid=1; Path=/", cookiesViaHeader.header("Set-Cookie"));
    assertEquals("csrf=2; Path=/", cookiesViaHeader.headers().get("set-cookie"));

    final Response<?> cookiesViaHelper = Response.ok()
      .cookie("a=1; HttpOnly")
      .cookie("b=2; Secure")
      .addHeader("Vary", "Accept")
      .addHeader("Vary", "Accept-Encoding")
      .build();
    assertEquals(List.of("a=1; HttpOnly", "b=2; Secure"), cookiesViaHelper.headers("Set-Cookie"));
    assertEquals(List.of("Accept", "Accept-Encoding"), cookiesViaHelper.headers("vary"));

    final Response<?> copied = Response.status(200)
      .headers(cookiesViaHelper.headerMap())
      .build();
    assertEquals(cookiesViaHelper.headerMap(), copied.headerMap());

    final Response<?> withTrace = cookiesViaHelper.withHeader("X-Trace", "t1");
    assertEquals("t1", withTrace.header("X-Trace"));
    assertEquals(List.of("a=1; HttpOnly", "b=2; Secure"), withTrace.headers("Set-Cookie"));
    assertNull(cookiesViaHelper.header("X-Trace"));

    final Response<?> withExtraCookie = withTrace.withAddedHeader("Set-Cookie", "c=3");
    assertEquals(List.of("a=1; HttpOnly", "b=2; Secure", "c=3"), withExtraCookie.headers("Set-Cookie"));
    assertEquals(List.of("a=1; HttpOnly", "b=2; Secure"), withTrace.headers("Set-Cookie"));
  }
}
