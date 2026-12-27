package io.iridium4j.web.response;

import io.iridium4j.core.util.HttpHeaderUtils;
import io.iridium4j.web.view.View;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Immutable HTTP response with a status code, multi-value headers, body and
 * response type.
 *
 * @param <T> the body type
 */
public final class Response<T> {

  private static final String SET_COOKIE = "Set-Cookie";
  private static final Map<String, String> EMPTY = Map.of();
  private static final Map<String, List<String>> EMPTY_MULTI = Map.of();

  private final int status;
  private final Map<String, List<String>> multiHeaders;
  private final Map<String, String> headers;
  private final ResponseType responseType;
  private final T body;

  private Response(
    final int status,
    final Map<String, List<String>> multiHeaders,
    final Map<String, String> headers,
    final ResponseType responseType,
    final T body
  ) {
    this.status = status;
    this.multiHeaders = multiHeaders;
    this.headers = headers;
    this.responseType = Objects.requireNonNull(responseType, "responseType");
    this.body = body;
  }

  /**
   * Returns the HTTP status code.
   *
   * @return the HTTP status code
   */
  public int status() {
    return this.status;
  }

  /**
   * Returns an immutable single-value view of the response headers, mapping
   * each header name to its last value.
   *
   * @return the immutable single-value response headers
   */
  public Map<String, String> headers() {
    return this.headers;
  }

  /**
   * Returns all response headers as an ordered, immutable multi-value map.
   *
   * @return the immutable multi-value response headers
   */
  public Map<String, List<String>> headerMap() {
    return this.multiHeaders;
  }

  /**
   * Returns all values for a header using case-insensitive lookup.
   *
   * @param name the header name
   * @return an immutable list of header values, or an empty list when absent
   */
  public List<String> headers(final String name) {
    if (name == null || this.multiHeaders.isEmpty()) {
      return List.of();
    }

    final List<String> direct = this.multiHeaders.get(name);
    if (direct != null) {
      return direct;
    }

    for (final Map.Entry<String, List<String>> entry : this.multiHeaders.entrySet()) {
      if (entry.getKey().equalsIgnoreCase(name)) {
        return entry.getValue();
      }
    }

    return List.of();
  }

  /**
   * Returns the first value for a header using case-insensitive lookup, or
   * {@code null} when absent.
   *
   * @param name the header name
   * @return the first header value, or {@code null}
   */
  public String header(final String name) {
    final List<String> values = this.headers(name);
    return values.isEmpty() ? null : values.getFirst();
  }

  /**
   * Returns the response type used to serialize the body.
   *
   * @return the response type
   */
  public ResponseType responseType() {
    return this.responseType;
  }

  /**
   * Returns the response body, possibly {@code null}.
   *
   * @return the response body
   */
  public T body() {
    return this.body;
  }

  /**
   * Returns a copy of this response using a different response type.
   *
   * @param type the new response type
   * @return the copied response
   */
  public Response<T> withResponseType(final ResponseType type) {
    return new Response<>(
      this.status,
      this.multiHeaders,
      this.headers,
      Objects.requireNonNull(type, "responseType"),
      this.body
    );
  }

  /**
   * Returns a copy of this response with the given header set (replacing any
   * existing case-insensitive values for {@code name}) while preserving all
   * other multi-value headers.
   *
   * @param name  the header name
   * @param value the header value
   * @return the copied response
   */
  public Response<T> withHeader(final String name, final String value) {
    HttpHeaderUtils.validateHeaderName(name);
    HttpHeaderUtils.validateHeaderValue(value);

    final Map<String, List<String>> mutable = this.mutableHeadersCopy();
    putReplacing(mutable, name, value);
    return this.copyWithHeaders(mutable);
  }

  /**
   * Returns a copy of this response with an additional value appended for the
   * given header name while preserving all existing headers and values.
   *
   * @param name  the header name
   * @param value the header value
   * @return the copied response
   */
  public Response<T> withAddedHeader(final String name, final String value) {
    HttpHeaderUtils.validateHeaderName(name);
    HttpHeaderUtils.validateHeaderValue(value);

    final Map<String, List<String>> mutable = this.mutableHeadersCopy();
    putAppending(mutable, name, value);
    return this.copyWithHeaders(mutable);
  }

  private Map<String, List<String>> mutableHeadersCopy() {
    final Map<String, List<String>> mutable = new LinkedHashMap<>(Math.max(4, this.multiHeaders.size() + 1));
    for (final Map.Entry<String, List<String>> entry : this.multiHeaders.entrySet()) {
      mutable.put(entry.getKey(), new ArrayList<>(entry.getValue()));
    }
    return mutable;
  }

  private Response<T> copyWithHeaders(final Map<String, List<String>> mutable) {
    final Map<String, List<String>> frozenMulti = freezeMulti(mutable);
    final Map<String, String> frozenSingle = freezeSingle(frozenMulti);
    return new Response<>(this.status, frozenMulti, frozenSingle, this.responseType, this.body);
  }

  /**
   * Starts a {@code 200 OK} response.
   *
   * @return a builder for the response
   */
  public static BodyBuilder ok() {
    return status(200);
  }

  /**
   * Creates a {@code 200 OK} response with a body.
   *
   * @param body the response body
   * @param <T>  the body type
   * @return the response
   */
  public static <T> Response<T> ok(final T body) {
    return new Response<>(200, EMPTY_MULTI, EMPTY, ResponseType.of(body), body);
  }

  /**
   * Creates a {@code 200 OK} response with a body and explicit response type.
   *
   * @param body         the response body
   * @param responseType the response type
   * @param <T>          the body type
   * @return the response
   */
  public static <T> Response<T> ok(final T body, final ResponseType responseType) {
    return new Response<>(200, EMPTY_MULTI, EMPTY, responseType, body);
  }

  /**
   * Creates a {@code 200 OK} HTML response for the named view.
   *
   * @param name the view name
   * @return the view response
   */
  public static Response<View> view(final String name) {
    return ok(View.of(name));
  }

  /**
   * Creates a {@code 200 OK} HTML response with raw HTML content.
   *
   * @param html the HTML content
   * @return the HTML response
   */
  public static Response<String> html(final String html) {
    return ok(html, ResponseType.HTML);
  }

  /**
   * Starts a response with the given status code.
   *
   * @param status the HTTP status code
   * @return a builder for the response
   */
  public static BodyBuilder status(final int status) {
    return new DefaultBodyBuilder(status);
  }

  /**
   * Starts a {@code 404 Not Found} response.
   *
   * @return a builder for the response
   */
  public static BodyBuilder notFound() {
    return status(404);
  }

  /**
   * Starts a {@code 400 Bad Request} response.
   *
   * @return a builder for the response
   */
  public static BodyBuilder badRequest() {
    return status(400);
  }

  /**
   * Starts a {@code 415 Unsupported Media Type} response.
   *
   * @return a builder for the response
   */
  public static BodyBuilder unsupportedMediaType() {
    return status(415);
  }

  /**
   * Starts a {@code 204 No Content} response.
   *
   * @return a builder for the response
   */
  public static BodyBuilder noContent() {
    return status(204);
  }

  /**
   * Starts a {@code 201 Created} response with a {@code Location} header.
   *
   * @param location the value of the {@code Location} header
   * @return a builder for the response
   */
  public static BodyBuilder created(final String location) {
    return new DefaultBodyBuilder(201).header("Location", location);
  }

  private static String findKeyIgnoreCase(final Map<String, List<String>> map, final String name) {
    if (map.containsKey(name)) {
      return name;
    }

    for (final String key : map.keySet()) {
      if (key.equalsIgnoreCase(name)) {
        return key;
      }
    }

    return null;
  }

  private static void putReplacing(
    final Map<String, List<String>> map,
    final String name,
    final String value
  ) {
    final String existing = findKeyIgnoreCase(map, name);
    if (existing != null && !existing.equals(name)) {
      map.remove(existing);
    }

    final List<String> list = new ArrayList<>(1);
    list.add(value);
    map.put(name, list);
  }

  private static void putAppending(
    final Map<String, List<String>> map,
    final String name,
    final String value
  ) {
    final String existing = findKeyIgnoreCase(map, name);
    if (existing == null) {
      final List<String> list = new ArrayList<>(1);
      list.add(value);
      map.put(name, list);
      return;
    }

    final List<String> values = existing.equals(name) ? map.get(existing) : map.remove(existing);
    values.add(value);
    map.put(name, values);
  }

  private static Map<String, List<String>> freezeMulti(final Map<String, List<String>> source) {
    if (source == null || source.isEmpty()) {
      return EMPTY_MULTI;
    }

    final Map<String, List<String>> copy = new LinkedHashMap<>(source.size());
    for (final Map.Entry<String, List<String>> entry : source.entrySet()) {
      if (!entry.getValue().isEmpty()) {
        copy.put(entry.getKey(), List.copyOf(entry.getValue()));
      }
    }

    return copy.isEmpty() ? EMPTY_MULTI : Collections.unmodifiableMap(copy);
  }

  private static Map<String, String> freezeSingle(final Map<String, List<String>> multi) {
    if (multi.isEmpty()) {
      return EMPTY;
    }

    final Map<String, String> single = new LinkedHashMap<>(multi.size());
    for (final Map.Entry<String, List<String>> entry : multi.entrySet()) {
      single.put(entry.getKey(), entry.getValue().getLast());
    }

    return Collections.unmodifiableMap(single);
  }

  /**
   * Fluent builder for responses.
   */
  public interface BodyBuilder {

    /**
     * Sets a response header, replacing previous values except for
     * {@code Set-Cookie}, which appends to preserve multiple cookies.
     *
     * @param name  the header name
     * @param value the header value
     * @return this builder
     */
    BodyBuilder header(final String name, final String value);

    /**
     * Appends a response header value without overwriting existing values for
     * the same header name.
     *
     * @param name  the header name
     * @param value the header value
     * @return this builder
     */
    BodyBuilder addHeader(final String name, final String value);

    /**
     * Appends a {@code Set-Cookie} header value.
     *
     * @param setCookieValue the raw {@code Set-Cookie} header value
     * @return this builder
     */
    BodyBuilder cookie(final String setCookieValue);

    /**
     * Appends all multi-value headers from the supplied map.
     *
     * @param headers the headers to copy
     * @return this builder
     */
    BodyBuilder headers(final Map<String, List<String>> headers);

    /**
     * Sets the response type used to serialize the body.
     *
     * @param responseType the response type
     * @return this builder
     */
    BodyBuilder responseType(final ResponseType responseType);

    /**
     * Builds the response with the given body.
     *
     * @param body the response body
     * @param <T>  the body type
     * @return the response
     */
    <T> Response<T> body(final T body);

    /**
     * Builds a response without a body.
     *
     * @param <T> the body type
     * @return the response
     */
    <T> Response<T> build();
  }

  private static final class DefaultBodyBuilder implements BodyBuilder {

    private final int status;
    private Map<String, List<String>> headers;
    private ResponseType responseType;

    private DefaultBodyBuilder(final int status) {
      this.status = status;
    }

    @Override
    public BodyBuilder header(final String name, final String value) {
      HttpHeaderUtils.validateHeaderName(name);
      HttpHeaderUtils.validateHeaderValue(value);

      if (SET_COOKIE.equalsIgnoreCase(name)) {
        return this.addHeader(name, value);
      }

      this.ensureHeaders();
      putReplacing(this.headers, name, value);
      return this;
    }

    @Override
    public BodyBuilder addHeader(final String name, final String value) {
      HttpHeaderUtils.validateHeaderName(name);
      HttpHeaderUtils.validateHeaderValue(value);

      this.ensureHeaders();
      putAppending(this.headers, name, value);
      return this;
    }

    @Override
    public BodyBuilder cookie(final String setCookieValue) {
      return this.addHeader(SET_COOKIE, setCookieValue);
    }

    @Override
    public BodyBuilder headers(final Map<String, List<String>> headers) {
      if (headers == null) {
        throw new IllegalArgumentException("Headers must not be null");
      }

      for (final Map.Entry<String, List<String>> entry : headers.entrySet()) {
        final String name = entry.getKey();
        final List<String> values = entry.getValue();
        HttpHeaderUtils.validateHeaderName(name);
        if (values == null) {
          throw new IllegalArgumentException("Header values must not be null");
        }
        for (final String value : values) {
          this.addHeader(name, value);
        }
      }

      return this;
    }

    @Override
    public BodyBuilder responseType(final ResponseType responseType) {
      if (responseType == null) {
        throw new IllegalArgumentException("Response type must not be null");
      }

      this.responseType = responseType;
      return this;
    }

    @Override
    public <T> Response<T> body(final T body) {
      final Map<String, List<String>> frozenMulti = freezeMulti(this.headers);
      final Map<String, String> frozenSingle = freezeSingle(frozenMulti);
      return new Response<>(this.status, frozenMulti, frozenSingle, this.type(body), body);
    }

    @Override
    public <T> Response<T> build() {
      final Map<String, List<String>> frozenMulti = freezeMulti(this.headers);
      final Map<String, String> frozenSingle = freezeSingle(frozenMulti);
      return new Response<>(this.status, frozenMulti, frozenSingle, this.type(null), null);
    }

    private void ensureHeaders() {
      if (this.headers == null) {
        this.headers = new LinkedHashMap<>(8);
      }
    }

    private ResponseType type(final Object body) {
      return this.responseType == null ? ResponseType.of(body) : this.responseType;
    }
  }
}
