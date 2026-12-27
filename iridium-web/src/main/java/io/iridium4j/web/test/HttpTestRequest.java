package io.iridium4j.web.test;

import io.iridium4j.core.result.Result;
import io.iridium4j.core.util.StringUtils;
import io.iridium4j.serialization.Serializers;
import io.iridium4j.web.response.Response;
import io.iridium4j.web.response.ResponseWriter;
import io.iridium4j.web.router.Request;
import io.iridium4j.web.router.Router;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Fluent builder for HTTP requests sent through {@link HttpTestClient}.
 */
public final class HttpTestRequest {

  private static final Logger log = LoggerFactory.getLogger(HttpTestRequest.class);

  private final Supplier<String> baseUrlSupplier;
  private final HttpClient httpClient;
  private final Router router;
  private final ResponseWriter responseWriter;
  private final String method;
  private final String path;
  private final Map<String, List<String>> headers = new LinkedHashMap<>();
  private final Map<String, List<String>> queryParams = new LinkedHashMap<>();
  private byte[] body;

  /**
   * Creates a test HTTP request builder targeting either a live HTTP client or
   * an in-process {@link Router}.
   *
   * @param baseUrlSupplier supplier returning the server base URL for live requests
   * @param httpClient      HTTP client used for live requests
   * @param router          in-process router used for mock requests, or {@code null}
   * @param responseWriter  serializer used for mock responses, or {@code null} for default
   * @param method          HTTP method name
   * @param path            request path, optionally including an inline query string
   */
  HttpTestRequest(
      final Supplier<String> baseUrlSupplier,
      final HttpClient httpClient,
      final Router router,
      final ResponseWriter responseWriter,
      final String method,
      final String path
  ) {
    this.baseUrlSupplier = baseUrlSupplier;
    this.httpClient = httpClient;
    this.router = router;
    this.responseWriter = responseWriter != null ? responseWriter : new ResponseWriter();
    this.method = method.toUpperCase(Locale.ROOT);
    this.path = path;
  }

  /**
   * Adds a header value.
   *
   * @param name  header name
   * @param value header value
   * @return this request builder
   */
  public HttpTestRequest header(final String name, final String value) {
    Objects.requireNonNull(name, "name must not be null");
    Objects.requireNonNull(value, "value must not be null");
    this.headers.computeIfAbsent(name, ignored -> new ArrayList<>()).add(value);
    return this;
  }

  /**
   * Adds multiple single-value headers.
   *
   * @param values headers to add
   * @return this request builder
   */
  public HttpTestRequest headers(final Map<String, String> values) {
    Objects.requireNonNull(values, "values must not be null");
    values.forEach(this::header);
    return this;
  }

  /**
   * Adds a query parameter value.
   *
   * @param name  parameter name
   * @param value parameter value
   * @return this request builder
   */
  public HttpTestRequest query(final String name, final String value) {
    Objects.requireNonNull(name, "name must not be null");
    Objects.requireNonNull(value, "value must not be null");
    this.queryParams.computeIfAbsent(name, ignored -> new ArrayList<>()).add(value);
    return this;
  }

  /**
   * Adds multiple single-value query parameters.
   *
   * @param values query parameters to add
   * @return this request builder
   */
  public HttpTestRequest query(final Map<String, String> values) {
    Objects.requireNonNull(values, "values must not be null");
    values.forEach(this::query);
    return this;
  }

  /**
   * Sets the {@code Content-Type} header.
   *
   * @param value content type value
   * @return this request builder
   */
  public HttpTestRequest contentType(final String value) {
    Objects.requireNonNull(value, "value must not be null");
    this.headers.put("Content-Type", new ArrayList<>(List.of(value)));
    return this;
  }

  /**
   * Sets the {@code Accept} header.
   *
   * @param value accept value
   * @return this request builder
   */
  public HttpTestRequest accept(final String value) {
    Objects.requireNonNull(value, "value must not be null");
    this.headers.put("Accept", new ArrayList<>(List.of(value)));
    return this;
  }

  /**
   * Serializes {@code payload} as JSON and sets {@code Content-Type: application/json}.
   *
   * @param payload value to serialize
   * @return this request builder
   */
  public HttpTestRequest json(final Object payload) {
    Objects.requireNonNull(payload, "payload must not be null");
    final Result<byte[], Exception> serialized = Serializers.json().serializeBytes(payload);
    if (serialized.isErr()) {
      throw new IllegalStateException("Failed to serialize JSON request body", serialized.unwrapErr());
    }
    this.body = serialized.unwrap();
    return this.contentType("application/json");
  }

  /**
   * Serializes {@code payload} as XML and sets {@code Content-Type: application/xml}.
   *
   * @param payload value to serialize
   * @return this request builder
   */
  public HttpTestRequest xml(final Object payload) {
    Objects.requireNonNull(payload, "payload must not be null");
    final Result<byte[], Exception> serialized = Serializers.xml().serializeBytes(payload);
    if (serialized.isErr()) {
      throw new IllegalStateException("Failed to serialize XML request body", serialized.unwrapErr());
    }
    this.body = serialized.unwrap();
    return this.contentType("application/xml");
  }

  /**
   * Sets a UTF-8 plain-text request body and {@code Content-Type: text/plain; charset=utf-8}
   * if no content type has been set.
   *
   * @param text request body text
   * @return this request builder
   */
  public HttpTestRequest text(final String text) {
    Objects.requireNonNull(text, "text must not be null");
    this.body = text.getBytes(StandardCharsets.UTF_8);
    if (!this.hasHeaderIgnoreCase("Content-Type")) {
      this.contentType("text/plain; charset=utf-8");
    }
    return this;
  }

  /**
   * Sets raw request body bytes.
   *
   * @param bytes request body bytes
   * @return this request builder
   */
  public HttpTestRequest bytes(final byte[] bytes) {
    Objects.requireNonNull(bytes, "bytes must not be null");
    this.body = bytes.clone();
    return this;
  }

  /**
   * Executes the request and returns an {@link HttpTestResponse} without
   * throwing on 4xx or 5xx status codes.
   *
   * @return the HTTP response
   */
  public HttpTestResponse send() {
    if (this.router != null) {
      return this.sendMock();
    }
    return this.sendLive();
  }

  private HttpTestResponse sendLive() {
    final String baseUrl = this.baseUrlSupplier.get();
    final String targetPath = this.path.startsWith("/") ? this.path : "/" + this.path;
    final String url = baseUrl + targetPath + this.encodeQueryString();
    final HttpRequest.BodyPublisher publisher = this.body == null
        ? HttpRequest.BodyPublishers.noBody()
        : HttpRequest.BodyPublishers.ofByteArray(this.body);

    final HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
        .timeout(Duration.ofSeconds(30))
        .method(this.method, publisher);

    for (final Map.Entry<String, List<String>> entry : this.headers.entrySet()) {
      for (final String value : entry.getValue()) {
        builder.header(entry.getKey(), value);
      }
    }

    try {
      final HttpResponse<byte[]> response = this.httpClient.send(
          builder.build(),
          HttpResponse.BodyHandlers.ofByteArray()
      );
      return new HttpTestResponse(response.statusCode(), response.headers().map(), response.body());
    } catch (final Exception failure) {
      if (failure instanceof InterruptedException) {
        Thread.currentThread().interrupt();
      }
      throw new IllegalStateException("HTTP request failed: " + this.method + " " + url, failure);
    }
  }

  private HttpTestResponse sendMock() {
    final Map<String, List<String>> frozenHeaders = this.copyMultiMap(this.headers);
    final Map<String, List<String>> mergedQuery = this.mergeInlineQuery();
    final String cleanPath = this.stripQuery(this.path);
    final Request request = new Request(
        this.method,
        cleanPath,
        frozenHeaders,
        mergedQuery,
        Map.of(),
        this.body
    );

    try {
      final Response<?> response = this.router.dispatch(request);
      if (response == null) {
        log.error("Handler returned no response for {} {}", this.method, cleanPath);
        return this.mockErrorResponse();
      }

      final Result<byte[], Exception> serialized = this.responseWriter.writeBody(response);
      if (serialized.isErr()) {
        log.error("Unable to serialize response for {} {}", this.method, cleanPath, serialized.unwrapErr());
        return this.mockErrorResponse();
      }

      final Map<String, List<String>> responseHeaders = new LinkedHashMap<>();
      response.headerMap().forEach((name, values) -> responseHeaders.put(name, List.copyOf(values)));

      final String contentType = this.responseWriter.contentType(response);
      if (!StringUtils.blank(contentType)) {
        this.removeHeaderIgnoreCase(responseHeaders, "Content-Type");
        responseHeaders.put("Content-Type", List.of(contentType));
      } else {
        this.removeHeaderIgnoreCase(responseHeaders, "Content-Type");
      }

      return new HttpTestResponse(response.status(), responseHeaders, serialized.unwrap());
    } catch (final Exception failure) {
      log.error("Unhandled exception while processing {} {}", this.method, cleanPath, failure);
      return this.mockErrorResponse();
    }
  }

  private HttpTestResponse mockErrorResponse() {
    final byte[] errorBody = StringUtils.utf8("Internal Server Error");
    return new HttpTestResponse(
        500,
        Map.of("Content-Type", List.of("text/plain; charset=utf-8")),
        errorBody
    );
  }

  private String encodeQueryString() {
    if (this.queryParams.isEmpty()) {
      return "";
    }

    final StringBuilder sb = new StringBuilder();
    final String separator = this.path.contains("?") ? "&" : "?";
    boolean first = true;
    for (final Map.Entry<String, List<String>> entry : this.queryParams.entrySet()) {
      for (final String value : entry.getValue()) {
        sb.append(first ? separator : "&");
        first = false;
        sb.append(URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8));
        sb.append('=');
        sb.append(URLEncoder.encode(value, StandardCharsets.UTF_8));
      }
    }
    return sb.toString();
  }

  private Map<String, List<String>> mergeInlineQuery() {
    final Map<String, List<String>> merged = new LinkedHashMap<>();
    final int idx = this.path.indexOf('?');
    if (idx >= 0 && idx + 1 < this.path.length()) {
      final String rawQuery = this.path.substring(idx + 1);
      for (final String pair : rawQuery.split("&")) {
        if (pair.isEmpty()) {
          continue;
        }
        final int eq = pair.indexOf('=');
        final String key = eq >= 0 ? pair.substring(0, eq) : pair;
        final String value = eq >= 0 ? pair.substring(eq + 1) : "";
        merged.computeIfAbsent(key, ignored -> new ArrayList<>()).add(value);
      }
    }
    this.queryParams.forEach((key, values) ->
        merged.computeIfAbsent(key, ignored -> new ArrayList<>()).addAll(values));
    return this.copyMultiMap(merged);
  }

  private String stripQuery(final String rawPath) {
    final int idx = rawPath.indexOf('?');
    return idx >= 0 ? rawPath.substring(0, idx) : rawPath;
  }

  private boolean hasHeaderIgnoreCase(final String target) {
    for (final String name : this.headers.keySet()) {
      if (name.equalsIgnoreCase(target)) {
        return true;
      }
    }
    return false;
  }

  private void removeHeaderIgnoreCase(final Map<String, List<String>> map, final String target) {
    map.keySet().removeIf(name -> name.equalsIgnoreCase(target));
  }

  private Map<String, List<String>> copyMultiMap(final Map<String, List<String>> source) {
    if (source.isEmpty()) {
      return Map.of();
    }
    final Map<String, List<String>> copy = new LinkedHashMap<>(source.size());
    source.forEach((key, values) -> copy.put(key, List.copyOf(values)));
    return Map.copyOf(copy);
  }
}
