package cc.asylum.iridium.web.router;

import cc.asylum.iridium.core.util.Lists;
import cc.asylum.iridium.core.util.Paths;

import java.io.InputStream;
import java.util.*;
import java.util.Map.Entry;
import java.util.function.Supplier;

/**
 * Immutable HTTP request with headers, query parameters, path variables and an
 * optional body.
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
    String first(String name);

    /**
     * Returns all values of a header using a case-insensitive lookup.
     *
     * @param name the header name
     * @return the values, or an empty list when absent
     */
    List<String> values(String name);

    /**
     * Returns a materialized snapshot of all headers.
     *
     * @return all request headers
     */
    Map<String, List<String>> snapshot();
  }

  private final String method;
  private final String path;
  private final String[] segments;

  private final Map<String, List<String>> headerMap;
  private final Map<String, List<String>> headers;
  private final HeaderSource headerSource;

  private final Map<String, ? extends Collection<String>> queryParameters;
  private final Map<String, String> pathVariables;

  private final byte[] body;
  private final Supplier<InputStream> input;

  /**
   * Creates a request with a materialized body.
   *
   * @param method the HTTP method
   * @param path the request path
   * @param headers the request headers
   * @param queryParameters the query parameters
   * @param pathVariables the path variables
   * @param body the request body, possibly {@code null}
   */
  public Request(
      final String method,
      final String path,
      final Map<String, List<String>> headers,
      final Map<String, ? extends Collection<String>> queryParameters,
      final Map<String, String> pathVariables,
      final byte[] body) {
    this(
        method,
        path,
        null,
        null,
        headers,
        null,
        queryParameters,
        pathVariables,
        body,
        null);
  }

  /**
   * Creates a request whose body is supplied lazily through an input stream.
   *
   * @param method the HTTP method
   * @param path the request path
   * @param segments the pre-split path segments, or {@code null}
   * @param headerMap the request headers
   * @param queryParameters the query parameters
   * @param input supplier of the request body stream
   */
  public Request(
      final String method,
      final String path,
      final String[] segments,
      final Map<String, List<String>> headerMap,
      final Map<String, ? extends Collection<String>> queryParameters,
      final Supplier<InputStream> input) {
    this(
        method,
        path,
        segments,
        headerMap,
        null,
        null,
        queryParameters,
        Map.of(),
        null,
        input);
  }

  /**
   * Creates a request backed by a lazy header provider.
   *
   * @param method the HTTP method
   * @param path the request path
   * @param segments the pre-split path segments, or {@code null}
   * @param headerSource the lazy header provider
   * @param queryParameters the query parameters
   * @param input supplier of the request body stream
   * @return the created request
   */
  public static Request withHeaderSource(
      final String method,
      final String path,
      final String[] segments,
      final HeaderSource headerSource,
      final Map<String, ? extends Collection<String>> queryParameters,
      final Supplier<InputStream> input) {
    return new Request(
        method,
        path,
        segments,
        null,
        null,
        headerSource,
        queryParameters,
        Map.of(),
        null,
        input);
  }

  private Request(
      final String method,
      final String path,
      final String[] segments,
      final Map<String, List<String>> headerMap,
      final Map<String, List<String>> headers,
      final HeaderSource headerSource,
      final Map<String, ? extends Collection<String>> queryParameters,
      final Map<String, String> pathVariables,
      final byte[] body,
      final Supplier<InputStream> input) {
    this.method = method;
    this.path = path;
    this.segments = segments;
    this.headerMap = headerMap;
    this.headers = headers;
    this.headerSource = headerSource;
    this.queryParameters = queryParameters;
    this.pathVariables = pathVariables;
    this.body = body;
    this.input = input;
  }

  /**
   * @return the HTTP method
   */
  public String method() {
    return method;
  }

  /**
   * @return the request path
   */
  public String path() {
    return path;
  }

  /**
   * @return the pre-split path segments, or {@code null} when not provided
   */
  public String[] segments() {
    return segments;
  }

  /**
   * @return the header map supplied to the server, possibly {@code null}
   */
  public Map<String, List<String>> headerMap() {
    if (headerMap != null) {
      return headerMap;
    }
    return headerSource == null ? null : headerSource.snapshot();
  }

  /**
   * @return the headers, possibly {@code null}
   */
  public Map<String, List<String>> headers() {
    if (headers != null) {
      return headers;
    }
    return headerSource == null ? null : headerSource.snapshot();
  }

  /**
   * @return the query parameters
   */
  public Map<String, ? extends Collection<String>> queryParameters() {
    return queryParameters;
  }

  /**
   * @return the path variables
   */
  public Map<String, String> pathVariables() {
    return pathVariables;
  }

  /**
   * @return the materialized body, possibly {@code null}
   */
  public byte[] body() {
    return body;
  }

  /**
   * Opens the request body stream.
   *
   * @return the input stream, or {@code null} when no supplier is configured
   */
  public InputStream input() {
    return input == null ? null : input.get();
  }

  /**
   * Returns the first value of a header.
   *
   * @param name the header name
   * @return the first value, or {@code null} when absent
   */
  public String header(final String name) {
    if (headerSource != null) {
      return name == null ? null : headerSource.first(name);
    }
    return Lists.first(headers(name));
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
    if (headerSource != null) {
      return headerSource.values(name);
    }

    final Map<String, List<String>> source = headerMap != null ? headerMap : headers;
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
    if (queryParameters == null || name == null) {
      return null;
    }

    return Lists.first(queryParameters.get(name));
  }

  /**
   * Returns the value of a path variable.
   *
   * @param name the variable name
   * @return the value, or {@code null} when absent
   */
  public String pathVariable(final String name) {
    return pathVariables == null ? null : pathVariables.get(name);
  }

  /**
   * Returns a copy of this request with different path variables.
   *
   * @param variables the new path variables
   * @return the copied request
   */
  public Request withPathVariables(final Map<String, String> variables) {
    return new Request(
        method,
        path,
        segments,
        headerMap,
        headers,
        headerSource,
        queryParameters,
        variables,
        body,
        input);
  }

  /**
   * Returns a copy of this request with a materialized body.
   *
   * @param bytes the new body
   * @return the copied request
   */
  public Request withBody(final byte[] bytes) {
    return new Request(
        method,
        path,
        segments,
        headerMap,
        headers,
        headerSource,
        queryParameters,
        pathVariables,
        bytes,
        input);
  }

  /**
   * Splits a path into its non-empty segments.
   *
   * @param path the path to split
   * @return the path segments
   */
  public static String[] split(final String path) {
    return Paths.segments(path);
  }

  /**
   * Normalizes an HTTP method to upper case.
   *
   * @param method the method, possibly {@code null}
   * @return the upper-cased method, or an empty string when {@code null}
   */
  public static String normalizeMethod(final String method) {
    if (method == null) {
      return "";
    }
    for (int i = 0; i < method.length(); i++) {
      final char c = method.charAt(i);
      if (c >= 'a' && c <= 'z') {
        return method.toUpperCase(Locale.ROOT);
      }
    }
    return method;
  }
}
