package io.iridium4j.web.test;

import io.iridium4j.core.result.Result;
import io.iridium4j.serialization.Serializers;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Immutable HTTP response returned by {@link HttpTestRequest#send()} with
 * fluent assertion and deserialization helpers.
 */
public final class HttpTestResponse {

  private final int status;
  private final Map<String, List<String>> headers;
  private final byte[] body;

  /**
   * Creates an immutable test HTTP response snapshot.
   *
   * @param status  the HTTP status code
   * @param headers the response headers, may be {@code null}
   * @param body    the raw response body bytes, may be {@code null}
   */
  HttpTestResponse(
      final int status,
      final Map<String, List<String>> headers,
      final byte[] body
  ) {
    this.status = status;
    this.headers = freezeHeaders(headers);
    this.body = body == null ? new byte[0] : body.clone();
  }

  /**
   * Returns the HTTP status code.
   *
   * @return the status code
   */
  public int status() {
    return this.status;
  }

  /**
   * Returns all response headers as an immutable map.
   *
   * @return the response headers
   */
  public Map<String, List<String>> headers() {
    return this.headers;
  }

  /**
   * Returns the first value for a header name (case-insensitive), or
   * {@code null} if absent.
   *
   * @param name header name
   * @return the first header value, or {@code null}
   */
  public String header(final String name) {
    Objects.requireNonNull(name, "name must not be null");
    final List<String> values = this.headerValues(name);
    return values.isEmpty() ? null : values.getFirst();
  }

  /**
   * Returns all values for a header name (case-insensitive).
   *
   * @param name header name
   * @return immutable list of header values, possibly empty
   */
  public List<String> headerValues(final String name) {
    Objects.requireNonNull(name, "name must not be null");
    final List<String> direct = this.headers.get(name);
    if (direct != null) {
      return direct;
    }

    for (final Map.Entry<String, List<String>> entry : this.headers.entrySet()) {
      if (entry.getKey().equalsIgnoreCase(name)) {
        return entry.getValue();
      }
    }
    return List.of();
  }

  /**
   * Returns the {@code Content-Type} header value, or {@code null} if absent.
   *
   * @return the content type
   */
  public String contentType() {
    return this.header("Content-Type");
  }

  /**
   * Returns a copy of the raw response body bytes.
   *
   * @return the response bytes
   */
  public byte[] bodyBytes() {
    return this.body.clone();
  }

  /**
   * Decodes the response body as UTF-8 text.
   *
   * @return the response body string
   */
  public String bodyAsString() {
    return new String(this.body, StandardCharsets.UTF_8);
  }

  /**
   * Deserializes the response body from JSON using {@link Serializers#json()}.
   *
   * @param type target type
   * @param <T>  target type
   * @return deserialized value
   */
  public <T> T bodyAs(final Class<T> type) {
    Objects.requireNonNull(type, "type must not be null");
    final Result<T, Exception> result = Serializers.json().deserialize(this.body, type);
    if (result.isErr()) {
      throw new AssertionError(
          String.format("Failed to deserialize JSON response as %s (status %d, body: %s): %s",
              type.getName(), this.status, this.snippet(), result.unwrapErr().getMessage()),
          result.unwrapErr()
      );
    }
    return result.unwrap();
  }

  /**
   * Deserializes the response body from XML using {@link Serializers#xml()}.
   *
   * @param type target type
   * @param <T>  target type
   * @return deserialized value
   */
  public <T> T bodyAsXml(final Class<T> type) {
    Objects.requireNonNull(type, "type must not be null");
    final Result<T, Exception> result = Serializers.xml().deserialize(this.body, type);
    if (result.isErr()) {
      throw new AssertionError(
          String.format("Failed to deserialize XML response as %s (status %d, body: %s): %s",
              type.getName(), this.status, this.snippet(), result.unwrapErr().getMessage()),
          result.unwrapErr()
      );
    }
    return result.unwrap();
  }

  /**
   * Asserts that the HTTP status equals {@code expected}.
   *
   * @param expected expected status code
   * @return this response
   */
  public HttpTestResponse expectStatus(final int expected) {
    if (this.status != expected) {
      throw new AssertionError(
          String.format("Expected HTTP status %d but got %d (body: %s)", expected, this.status, this.snippet())
      );
    }
    return this;
  }

  /** Asserts status {@code 200 OK}. @return this response */
  public HttpTestResponse expectOk() {
    return this.expectStatus(200);
  }

  /** Asserts status {@code 201 Created}. @return this response */
  public HttpTestResponse expectCreated() {
    return this.expectStatus(201);
  }

  /** Asserts status {@code 204 No Content}. @return this response */
  public HttpTestResponse expectNoContent() {
    return this.expectStatus(204);
  }

  /** Asserts status {@code 400 Bad Request}. @return this response */
  public HttpTestResponse expectBadRequest() {
    return this.expectStatus(400);
  }

  /** Asserts status {@code 404 Not Found}. @return this response */
  public HttpTestResponse expectNotFound() {
    return this.expectStatus(404);
  }

  /** Asserts status {@code 500 Internal Server Error}. @return this response */
  public HttpTestResponse expectServerError() {
    return this.expectStatus(500);
  }

  /** Asserts a 2xx status code. @return this response */
  public HttpTestResponse expect2xx() {
    if (this.status < 200 || this.status >= 300) {
      throw new AssertionError(
          String.format("Expected 2xx HTTP status but got %d (body: %s)", this.status, this.snippet())
      );
    }
    return this;
  }

  /** Asserts a 4xx status code. @return this response */
  public HttpTestResponse expect4xx() {
    if (this.status < 400 || this.status >= 500) {
      throw new AssertionError(
          String.format("Expected 4xx HTTP status but got %d (body: %s)", this.status, this.snippet())
      );
    }
    return this;
  }

  /**
   * Asserts that a header exists.
   *
   * @param name header name (case-insensitive)
   * @return this response
   */
  public HttpTestResponse expectHeaderPresent(final String name) {
    Objects.requireNonNull(name, "name must not be null");
    if (this.header(name) == null) {
      throw new AssertionError(
          String.format("Expected header '%s' to be present, but headers were %s", name, this.headers.keySet())
      );
    }
    return this;
  }

  /**
   * Asserts that a header equals {@code expected}.
   *
   * @param name     header name (case-insensitive)
   * @param expected expected value
   * @return this response
   */
  public HttpTestResponse expectHeader(final String name, final String expected) {
    Objects.requireNonNull(name, "name must not be null");
    Objects.requireNonNull(expected, "expected must not be null");
    final String actual = this.header(name);
    if (!expected.equals(actual)) {
      throw new AssertionError(
          String.format("Expected header '%s' to equal '%s' but got '%s'", name, expected, actual)
      );
    }
    return this;
  }

  /**
   * Asserts that a header is present and satisfies {@code predicate}.
   *
   * @param name      header name (case-insensitive)
   * @param predicate predicate tested against the header value
   * @return this response
   */
  public HttpTestResponse expectHeader(final String name, final Predicate<String> predicate) {
    Objects.requireNonNull(name, "name must not be null");
    Objects.requireNonNull(predicate, "predicate must not be null");
    final String actual = this.header(name);
    if (actual == null || !predicate.test(actual)) {
      throw new AssertionError(
          String.format("Header '%s' with value '%s' did not match expected predicate", name, actual)
      );
    }
    return this;
  }

  /**
   * Asserts that {@code Content-Type} contains {@code expected}
   * (case-insensitive).
   *
   * @param expected expected media type substring
   * @return this response
   */
  public HttpTestResponse expectContentType(final String expected) {
    Objects.requireNonNull(expected, "expected must not be null");
    final String actual = this.contentType();
    if (actual == null || !actual.toLowerCase(Locale.ROOT).contains(expected.toLowerCase(Locale.ROOT))) {
      throw new AssertionError(
          String.format("Expected Content-Type containing '%s' but got '%s'", expected, actual)
      );
    }
    return this;
  }

  /**
   * Asserts that the UTF-8 response body contains {@code substring}.
   *
   * @param substring expected substring
   * @return this response
   */
  public HttpTestResponse expectBodyContains(final String substring) {
    Objects.requireNonNull(substring, "substring must not be null");
    final String text = this.bodyAsString();
    if (!text.contains(substring)) {
      throw new AssertionError(
          String.format("Expected response body to contain '%s' but got: %s", substring, this.snippet())
      );
    }
    return this;
  }

  /**
   * Asserts that the response body is empty.
   *
   * @return this response
   */
  public HttpTestResponse expectBodyEmpty() {
    if (this.body.length != 0) {
      throw new AssertionError(
          String.format("Expected empty response body but got %d bytes: %s", this.body.length, this.snippet())
      );
    }
    return this;
  }

  private String snippet() {
    final String text = this.bodyAsString();
    if (text.length() <= 200) {
      return text;
    }
    return text.substring(0, 200) + "...";
  }

  private static Map<String, List<String>> freezeHeaders(final Map<String, List<String>> source) {
    if (source == null || source.isEmpty()) {
      return Map.of();
    }
    final Map<String, List<String>> copy = new LinkedHashMap<>(source.size());
    source.forEach((key, values) -> copy.put(key, List.copyOf(values)));
    return Map.copyOf(copy);
  }
}
