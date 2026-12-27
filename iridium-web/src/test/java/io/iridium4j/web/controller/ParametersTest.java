package io.iridium4j.web.controller;

import io.iridium4j.web.router.Request;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ParametersTest {

  private enum Status {
    IN_PROGRESS,
    DONE
  }

  @Test
  void pathQueryAndHeaderFallbacks() {
    final Request request = new Request(
      "GET",
      "/users/4",
      Map.of("X-Trace", List.of("abc")),
      Map.of("q", List.of("found")),
      Map.of("id", "4"),
      "body".getBytes(StandardCharsets.UTF_8)
    );

    assertEquals("4", Parameters.pathVariable(request, "id", "missing"));
    assertEquals("missing", Parameters.pathVariable(request, "nope", "missing"));
    assertEquals("found", Parameters.query(request, "q", "none"));
    assertEquals("none", Parameters.query(request, "absent", "none"));
    assertEquals("abc", Parameters.header(request, "x-trace", "none"));
    assertEquals("none", Parameters.header(request, "missing", "none"));
    assertEquals(List.of("abc"), Parameters.headers(request, "X-Trace"));
    assertEquals("body", Parameters.body(request));
    assertArrayEquals("body".getBytes(StandardCharsets.UTF_8), Parameters.bodyBytes(request));
  }

  @Test
  void queriesCopyNonListCollectionsAndEmptyBodies() {
    final Set<String> values = new LinkedHashSet<>();
    values.add("a");
    values.add("b");
    final Request request = new Request("GET", "/", Map.of(), Map.of("tag", values), Map.of(), new byte[0]);

    assertEquals(List.of("a", "b"), Parameters.queries(request, "tag"));
    assertEquals(List.of(), Parameters.queries(request, "missing"));
    assertNull(Parameters.bodyBytes(request));
    assertNull(Parameters.text(new byte[0]));
    assertNull(Parameters.text(null));

    final Request noQuery = new Request("GET", "/", (String[]) null, null, null, () -> null);
    assertEquals(List.of(), Parameters.queries(noQuery, "tag"));
    assertNull(Parameters.bodyBytes(noQuery));
  }

  @Test
  void cookiesParseAcrossHeaders() {
    final Request request = new Request(
      "GET",
      "/",
      Map.of("Cookie", List.of(" theme=dark ; session=abc", "other=1; id=42 ;")),
      Map.of(),
      Map.of(),
      null
    );

    assertEquals("dark", Parameters.cookie(request, "theme", "none"));
    assertEquals("abc", Parameters.cookie(request, "session", "none"));
    assertEquals("42", Parameters.cookie(request, "id", "none"));
    assertEquals("none", Parameters.cookie(request, "missing", "none"));
    assertEquals("none", Parameters.cookie(new Request("GET", "/", Map.of(), Map.of(), Map.of(), null), "a", "none"));
  }

  @Test
  void validatesJsonContentTypes() {
    assertTrue(Parameters.isJsonContentType(requestWithContentType("application/json")));
    assertTrue(Parameters.isJsonContentType(requestWithContentType("APPLICATION/JSON; charset=utf-8")));
    assertTrue(Parameters.isJsonContentType(requestWithContentType("application/problem+json")));
    assertTrue(Parameters.isJsonContentType(requestWithContentType("application/vnd.api+json; charset=UTF-8")));
    assertTrue(Parameters.isJsonContentType(requestWithContentType("application/merge-patch+json")));

    assertFalse(Parameters.isJsonContentType(null));
    assertFalse(Parameters.isJsonContentType(new Request("POST", "/", Map.of(), Map.of(), Map.of(), null)));
    assertFalse(Parameters.isJsonContentType(requestWithContentType("")));
    assertFalse(Parameters.isJsonContentType(requestWithContentType("text/plain")));
    assertFalse(Parameters.isJsonContentType(requestWithContentType("application/x-www-form-urlencoded")));
    assertFalse(Parameters.isJsonContentType(requestWithContentType("multipart/form-data; boundary=abc")));
    assertFalse(Parameters.isJsonContentType(requestWithContentType("image/png")));
    assertFalse(Parameters.isJsonContentType(requestWithContentType("application/+json")));
    assertFalse(Parameters.isJsonContentType(requestWithContentType("application/a/b+json")));
  }

  @Test
  void parsesStrictBooleansUuidsCharsNumbersAndEnums() {
    assertTrue(Parameters.parseBoolean("true"));
    assertTrue(Parameters.parseBoolean("TRUE"));
    assertTrue(Parameters.parseBoolean("1"));
    assertTrue(Parameters.parseBoolean("yes"));
    assertTrue(Parameters.parseBoolean("on"));
    assertFalse(Parameters.parseBoolean("false"));
    assertFalse(Parameters.parseBoolean("FALSE"));
    assertFalse(Parameters.parseBoolean("0"));
    assertFalse(Parameters.parseBoolean("no"));
    assertFalse(Parameters.parseBoolean("off"));
    assertThrows(IllegalArgumentException.class, () -> Parameters.parseBoolean(null));
    assertThrows(IllegalArgumentException.class, () -> Parameters.parseBoolean(""));
    assertThrows(IllegalArgumentException.class, () -> Parameters.parseBoolean("2"));
    assertThrows(IllegalArgumentException.class, () -> Parameters.parseBoolean("tru"));
    assertThrows(IllegalArgumentException.class, () -> Parameters.parseBoolean("maybe"));

    final UUID expected = UUID.fromString("550e8400-e29b-41d4-a716-446655440000");
    assertEquals(expected, Parameters.parseUuid("550e8400-e29b-41d4-a716-446655440000"));
    assertThrows(IllegalArgumentException.class, () -> Parameters.parseUuid(null));
    assertThrows(IllegalArgumentException.class, () -> Parameters.parseUuid("1-2-3-4-5"));
    assertThrows(IllegalArgumentException.class, () -> Parameters.parseUuid("550e8400-e29b-41d4-a716-44665544000g"));

    assertEquals('A', Parameters.parseChar("A"));
    assertThrows(IllegalArgumentException.class, () -> Parameters.parseChar(null));
    assertThrows(IllegalArgumentException.class, () -> Parameters.parseChar(""));
    assertThrows(IllegalArgumentException.class, () -> Parameters.parseChar("AB"));

    assertEquals(new BigDecimal("12.34"), Parameters.parseBigDecimal("12.34"));
    assertThrows(NumberFormatException.class, () -> Parameters.parseBigDecimal("1e1000000"));
    assertEquals(new BigInteger("9876543210"), Parameters.parseBigInteger("9876543210"));
    assertThrows(NumberFormatException.class, () -> Parameters.parseBigInteger("1".repeat(2000)));

    assertEquals(Status.DONE, Parameters.parseEnum("DONE", Status.class));
    assertEquals(Status.IN_PROGRESS, Parameters.parseEnum("in-progress", Status.class));
    assertEquals(Status.IN_PROGRESS, Parameters.parseEnum(" in_progress ", Status.class));
    assertThrows(IllegalArgumentException.class, () -> Parameters.parseEnum(null, Status.class));
    assertThrows(IllegalArgumentException.class, () -> Parameters.parseEnum("unknown", Status.class));
  }

  private static Request requestWithContentType(final String contentType) {
    return new Request("POST", "/", Map.of("Content-Type", List.of(contentType)), Map.of(), Map.of(), null);
  }
}
