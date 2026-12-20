package cc.asylum.iridium.web.response;

import cc.asylum.iridium.web.view.View;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Immutable HTTP response with a status code, headers, body and response type.
 *
 * @param <T> the body type
 */
public final class Response<T> {

  private static final Map<String, String> EMPTY = Map.of();

  private final int status;
  private final Map<String, String> headers;
  private final ResponseType responseType;
  private final T body;

  private Response(
      final int status,
      final Map<String, String> headers,
      final ResponseType responseType,
      final T body) {
    this.status = status;
    this.headers = headers;
    this.responseType = Objects.requireNonNull(responseType, "responseType");
    this.body = body;
  }

  /**
   * @return the HTTP status code
   */
  public int status() {
    return status;
  }

  /**
   * @return the immutable response headers
   */
  public Map<String, String> headers() {
    return headers;
  }

  /**
   * @return the response type used to serialize the body
   */
  public ResponseType responseType() {
    return responseType;
  }

  /**
   * @return the response body, possibly {@code null}
   */
  public T body() {
    return body;
  }

  /**
   * Returns a copy of this response using a different response type.
   *
   * @param type the new response type
   * @return the copied response
   */
  public Response<T> withResponseType(final ResponseType type) {
    return new Response<>(status, headers, Objects.requireNonNull(type, "responseType"), body);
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
   * @param <T> the body type
   * @return the response
   */
  public static <T> Response<T> ok(final T body) {
    return new Response<>(200, EMPTY, ResponseType.of(body), body);
  }

  /**
   * Creates a {@code 200 OK} response with a body and explicit response type.
   *
   * @param body the response body
   * @param responseType the response type
   * @param <T> the body type
   * @return the response
   */
  public static <T> Response<T> ok(final T body, final ResponseType responseType) {
    return new Response<>(200, EMPTY, responseType, body);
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

  /**
   * Fluent builder for responses.
   */
  public interface BodyBuilder {

    /**
     * Adds a response header.
     *
     * @param name the header name
     * @param value the header value
     * @return this builder
     */
    BodyBuilder header(final String name, final String value);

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
     * @param <T> the body type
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
    private Map<String, String> headers;
    private ResponseType responseType;

    private DefaultBodyBuilder(final int status) {
      this.status = status;
    }

    @Override
    public BodyBuilder header(final String name, final String value) {
      if (name == null || value == null) {
        throw new IllegalArgumentException("Header name and value must not be null");
      }

      if (headers == null) {
        headers = new HashMap<>(8);
      }
      headers.put(name, value);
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
      return new Response<>(status, frozenHeaders(), type(body), body);
    }

    @Override
    public <T> Response<T> build() {
      return new Response<>(status, frozenHeaders(), type(null), null);
    }

    private Map<String, String> frozenHeaders() {
      return headers == null || headers.isEmpty() ? EMPTY : Map.copyOf(headers);
    }

    private ResponseType type(final Object body) {
      return responseType == null ? ResponseType.of(body) : responseType;
    }
  }
}
