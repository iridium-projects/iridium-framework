package io.iridium4j.web.router;

import io.iridium4j.core.util.ListUtils;
import io.iridium4j.core.util.PathUtils;
import io.iridium4j.core.util.StringUtils;

import java.io.InputStream;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Immutable HTTP request with headers, query parameters, path variables,
 * matched route metadata, and an optional body.
 */
public final class Request {

  /**
   * Lazy header provider used by server adapters to avoid copying all request
   * headers when only one header is inspected.
   */
  public interface HeaderSource {

    /**
     * Returns the first value of a header using a case-insensitive lookup.
     *
     * @param name the header name
     * @return the first value, or {@code null} when absent
     */
    String first(final String name);

    /**
     * Returns all values of a header using a case-insensitive lookup.
     *
     * @param name the header name
     * @return the values, or an empty list when absent
     */
    List<String> values(final String name);

    /**
     * Returns a materialized snapshot of all headers.
     *
     * @return all request headers
     */
    Map<String, List<String>> snapshot();
  }

  private final String method;
  private final String path;
  private final String rawPath;
  private final String[] segments;

  private final Map<String, List<String>> headerMap;
  private final Map<String, List<String>> headers;
  private final HeaderSource headerSource;

  private final Map<String, ? extends Collection<String>> queryParameters;
  private final Map<String, String> pathVariables;

  private final byte[] body;
  private final Supplier<InputStream> input;
  private final Route matchedRoute;

  /**
   * Creates a request with a materialized body.
   *
   * @param method          the HTTP method
   * @param path            the request path
   * @param headers         the request headers
   * @param queryParameters the query parameters
   * @param pathVariables   the path variables
   * @param body            the request body, possibly {@code null}
   */
  public Request(
    final String method,
    final String path,
    final Map<String, List<String>> headers,
    final Map<String, ? extends Collection<String>> queryParameters,
    final Map<String, String> pathVariables,
    final byte[] body
  ) {
    this(
      method,
      path,
      path,
      null,
      null,
      headers,
      null,
      queryParameters,
      pathVariables,
      body,
      null,
      null
    );
  }

  /**
   * Creates a request whose body is supplied lazily through an input stream.
   *
   * @param method          the HTTP method
   * @param path            the request path
   * @param segments        the pre-split path segments, or {@code null}
   * @param headerMap       the request headers
   * @param queryParameters the query parameters
   * @param input           supplier of the request body stream
   */
  public Request(
    final String method,
    final String path,
    final String[] segments,
    final Map<String, List<String>> headerMap,
    final Map<String, ? extends Collection<String>> queryParameters,
    final Supplier<InputStream> input
  ) {
    this(
      method,
      path,
      path,
      segments,
      headerMap,
      null,
      null,
      queryParameters,
      Map.of(),
      null,
      input,
      null
    );
  }

  /**
   * Creates a request backed by a lazy header provider.
   *
   * @param method          the HTTP method
   * @param path            the request path
   * @param segments        the pre-split path segments, or {@code null}
   * @param headerSource    the lazy header provider
   * @param queryParameters the query parameters
   * @param input           supplier of the request body stream
   * @return the created request
   */
  public static Request withHeaderSource(
    final String method,
    final String path,
    final String[] segments,
    final HeaderSource headerSource,
    final Map<String, ? extends Collection<String>> queryParameters,
    final Supplier<InputStream> input
  ) {
    return new Request(
      method,
      path,
      path,
      segments,
      null,
      null,
      headerSource,
      queryParameters,
      Map.of(),
      null,
      input,
      null
    );
  }

  private Request(
    final String method,
    final String path,
    final String rawPath,
    final String[] segments,
    final Map<String, List<String>> headerMap,
    final Map<String, List<String>> headers,
    final HeaderSource headerSource,
    final Map<String, ? extends Collection<String>> queryParameters,
    final Map<String, String> pathVariables,
    final byte[] body,
    final Supplier<InputStream> input,
    final Route matchedRoute
  ) {
    this.method = method;
    this.path = path;
    this.rawPath = rawPath;
    this.segments = segments;
    this.headerMap = headerMap;
    this.headers = headers;
    this.headerSource = headerSource;
    this.queryParameters = queryParameters;
    this.pathVariables = pathVariables;
    this.body = body;
    this.input = input;
    this.matchedRoute = matchedRoute;
  }

  /**
   * Returns the HTTP method.
   *
   * @return the HTTP method
   */
  public String method() {
    return this.method;
  }

  /**
   * Returns the normalized, percent-decoded request path.
   *
   * @return the request path
   */
  public String path() {
    return this.path;
  }

  /**
   * Returns the original raw request path as received before normalization and
   * segment percent-decoding.
   *
   * @return the raw request path
   */
  public String rawPath() {
    return this.rawPath;
  }

  /**
   * Returns the matched {@link Route} for this request, or empty when no route
   * matched (for example during {@code 404} middleware execution).
   *
   * @return the matched route, if any
   */
  public Optional<Route> matchedRoute() {
    return Optional.ofNullable(this.matchedRoute);
  }

  /**
   * Returns the pre-split path segments, or {@code null} when not provided.
   *
   * @return the path segments
   */
  public String[] segments() {
    return this.segments;
  }

  /**
   * Returns the header map supplied to the server, possibly {@code null}.
   *
   * @return the header map
   */
  public Map<String, List<String>> headerMap() {
    if (this.headerMap != null) {
      return this.headerMap;
    }
    return this.headerSource == null ? null : this.headerSource.snapshot();
  }

  /**
   * Returns the headers, possibly {@code null}.
   *
   * @return the headers
   */
  public Map<String, List<String>> headers() {
    if (this.headers != null) {
      return this.headers;
    }
    return this.headerSource == null ? null : this.headerSource.snapshot();
  }

  /**
   * Returns the query parameters.
   *
   * @return the query parameters
   */
  public Map<String, ? extends Collection<String>> queryParameters() {
    return this.queryParameters;
  }

  /**
   * Returns the path variables.
   *
   * @return the path variables
   */
  public Map<String, String> pathVariables() {
    return this.pathVariables;
  }

  /**
   * Returns the materialized body, possibly {@code null}.
   *
   * @return the body bytes
   */
  public byte[] body() {
    return this.body;
  }

  /**
   * Opens the request body stream.
   *
   * @return the input stream, or {@code null} when no supplier is configured
   */
  public InputStream input() {
    return this.input == null ? null : this.input.get();
  }

  /**
   * Returns the first value of a header.
   *
   * @param name the header name
   * @return the first value, or {@code null} when absent
   */
  public String header(final String name) {
    if (this.headerSource != null) {
      return name == null ? null : this.headerSource.first(name);
    }
    return ListUtils.first(this.headers(name));
  }

  /**
   * Returns all values of a header using a case-insensitive name match.
   *
   * @param name the header name
   * @return the values, or an empty list when absent
   */
  public List<String> headers(final String name) {
    if (name == null) {
      return List.of();
    }
    if (this.headerSource != null) {
      return this.headerSource.values(name);
    }

    final Map<String, List<String>> source = this.headerMap != null ? this.headerMap : this.headers;
    if (source == null) {
      return List.of();
    }

    final List<String> values = source.get(name);
    if (values != null) {
      return values;
    }

    final String normalized = name.toLowerCase(Locale.ROOT);
    for (final Entry<String, List<String>> entry : source.entrySet()) {
      final String key = entry.getKey();
      if (key != null && key.toLowerCase(Locale.ROOT).equals(normalized)) {
        return entry.getValue() == null ? List.of() : entry.getValue();
      }
    }

    return List.of();
  }

  /**
   * Returns the first value of a query parameter.
   *
   * @param name the parameter name
   * @return the first value, or {@code null} when absent
   */
  public String query(final String name) {
    if (this.queryParameters == null || name == null) {
      return null;
    }

    return ListUtils.first(this.queryParameters.get(name));
  }

  /**
   * Returns the value of a path variable.
   *
   * @param name the variable name
   * @return the value, or {@code null} when absent
   */
  public String pathVariable(final String name) {
    return this.pathVariables == null ? null : this.pathVariables.get(name);
  }

  /**
   * Returns a copy of this request populated with normalized routing metadata,
   * preserving {@link #rawPath()}.
   *
   * @param normalizedPath     the decoded normalized path
   * @param normalizedSegments the decoded path segments
   * @param variables          the captured path variables
   * @param route              the matched route, or {@code null} when unmatched
   * @return the copied request
   */
  public Request withRouting(
    final String normalizedPath,
    final String[] normalizedSegments,
    final Map<String, String> variables,
    final Route route
  ) {
    return new Request(
      this.method,
      normalizedPath,
      this.rawPath,
      normalizedSegments,
      this.headerMap,
      this.headers,
      this.headerSource,
      this.queryParameters,
      variables,
      this.body,
      this.input,
      route
    );
  }

  /**
   * Returns a copy of this request with different path variables.
   *
   * @param variables the new path variables
   * @return the copied request
   */
  public Request withPathVariables(final Map<String, String> variables) {
    return new Request(
      this.method,
      this.path,
      this.rawPath,
      this.segments,
      this.headerMap,
      this.headers,
      this.headerSource,
      this.queryParameters,
      variables,
      this.body,
      this.input,
      this.matchedRoute
    );
  }

  /**
   * Returns a copy of this request with a materialized body.
   *
   * @param bytes the new body
   * @return the copied request
   */
  public Request withBody(final byte[] bytes) {
    return new Request(
      this.method,
      this.path,
      this.rawPath,
      this.segments,
      this.headerMap,
      this.headers,
      this.headerSource,
      this.queryParameters,
      this.pathVariables,
      bytes,
      this.input,
      this.matchedRoute
    );
  }

  /**
   * Splits a path into its segments.
   *
   * @param path the path to split
   * @return the path segments
   */
  public static String[] split(final String path) {
    return PathUtils.segments(path);
  }

  /**
   * Normalizes an HTTP method to upper case.
   *
   * @param method the method, possibly {@code null}
   * @return the upper-cased method, or an empty string when {@code null}
   */
  public static String normalizeMethod(final String method) {
    return StringUtils.toUpperAscii(method);
  }
}
