package io.iridium4j.session;

import io.iridium4j.core.util.PathUtils;

import java.net.SocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Immutable read-only metadata captured from the HTTP upgrade request that
 * established a WebSocket connection.
 */
public final class WebSocketHandshake {

  private final String path;
  private final String uri;
  private final Map<String, List<String>> headers;
  private final Map<String, List<String>> queryParameters;
  private final Map<String, String> cookies;
  private final SocketAddress remoteAddress;

  /**
   * Creates a read-only handshake snapshot from explicit components.
   *
   * @param path            the normalized endpoint path
   * @param uri             the raw request URI
   * @param headers         the HTTP upgrade headers, possibly {@code null}
   * @param queryParameters the decoded query parameters, possibly {@code null}
   * @param cookies         the parsed request cookies, possibly {@code null}
   * @param remoteAddress   the remote peer address, possibly {@code null}
   */
  public WebSocketHandshake(
    final String path,
    final String uri,
    final Map<String, List<String>> headers,
    final Map<String, List<String>> queryParameters,
    final Map<String, String> cookies,
    final SocketAddress remoteAddress
  ) {
    final String normalizedPath = PathUtils.normalize(PathUtils.stripQuery(path));
    this.path = normalizedPath;
    this.uri = uri == null || uri.isEmpty() ? normalizedPath : uri;
    this.headers = freezeHeaders(headers);
    this.queryParameters = freezeMultiMap(queryParameters);
    this.cookies = freezeCookies(cookies);
    this.remoteAddress = remoteAddress;
  }

  /**
   * Creates a {@link WebSocketHandshake} from a raw HTTP upgrade URI, headers,
   * and remote address, automatically decoding UTF-8 query parameters and
   * parsing {@code Cookie} headers.
   *
   * @param uri           the raw request URI (e.g. {@code /chat?token=abc})
   * @param headers       the HTTP upgrade headers, possibly {@code null}
   * @param remoteAddress the remote peer address, possibly {@code null}
   * @return the immutable handshake snapshot
   */
  public static WebSocketHandshake of(
    final String uri,
    final Map<String, List<String>> headers,
    final SocketAddress remoteAddress
  ) {
    final String effectiveUri = uri == null || uri.isEmpty() ? "/" : uri;
    final String normalizedPath = PathUtils.normalize(PathUtils.stripQuery(effectiveUri));
    final Map<String, List<String>> frozenHeaders = freezeHeaders(headers);
    final Map<String, List<String>> query = parseQueryParameters(effectiveUri);
    final Map<String, String> parsedCookies = parseCookies(frozenHeaders);

    return new WebSocketHandshake(
      normalizedPath,
      effectiveUri,
      frozenHeaders,
      query,
      parsedCookies,
      remoteAddress
    );
  }

  /**
   * Creates an empty handshake for the given path, intended for unit-test stubs
   * and outbound client connections.
   *
   * @param path the endpoint path
   * @return an empty handshake snapshot
   */
  public static WebSocketHandshake empty(final String path) {
    final String normalized = PathUtils.normalize(PathUtils.stripQuery(path));
    return new WebSocketHandshake(normalized, normalized, Map.of(), Map.of(), Map.of(), null);
  }

  /**
   * Returns the normalized endpoint path (without query string).
   *
   * @return the normalized path
   */
  public String path() {
    return this.path;
  }

  /**
   * Returns the raw request URI (including query string if present).
   *
   * @return the raw URI
   */
  public String uri() {
    return this.uri;
  }

  /**
   * Returns the {@code Origin} header value (case-insensitive), or {@code null}
   * when absent.
   *
   * @return the origin header value, or {@code null}
   */
  public String origin() {
    return this.header("Origin");
  }

  /**
   * Returns all HTTP upgrade headers as an immutable multi-value map.
   *
   * @return the immutable headers
   */
  public Map<String, List<String>> headers() {
    return this.headers;
  }

  /**
   * Returns the first value of a header using case-insensitive lookup, or
   * {@code null} when absent.
   *
   * @param name the header name
   * @return the first value, or {@code null}
   */
  public String header(final String name) {
    final List<String> values = this.headers(name);
    return values.isEmpty() ? null : values.getFirst();
  }

  /**
   * Returns all values of a header using case-insensitive lookup.
   *
   * @param name the header name
   * @return an immutable list of values, or an empty list when absent
   */
  public List<String> headers(final String name) {
    if (name == null || this.headers.isEmpty()) {
      return List.of();
    }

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
   * Returns all decoded query parameters as an immutable multi-value map.
   *
   * @return the immutable query parameters
   */
  public Map<String, List<String>> queryParameters() {
    return this.queryParameters;
  }

  /**
   * Returns the first value of a query parameter, or {@code null} when absent.
   *
   * @param name the query parameter name
   * @return the first value, or {@code null}
   */
  public String query(final String name) {
    final List<String> values = this.queries(name);
    return values.isEmpty() ? null : values.getFirst();
  }

  /**
   * Returns all values of a query parameter.
   *
   * @param name the query parameter name
   * @return an immutable list of values, or an empty list when absent
   */
  public List<String> queries(final String name) {
    if (name == null || this.queryParameters.isEmpty()) {
      return List.of();
    }

    final List<String> values = this.queryParameters.get(name);
    return values == null ? List.of() : values;
  }

  /**
   * Returns all cookies parsed from {@code Cookie} headers as an immutable map.
   *
   * @return the immutable cookie map
   */
  public Map<String, String> cookies() {
    return this.cookies;
  }

  /**
   * Returns the value of the named cookie, or {@code null} when absent.
   *
   * @param name the cookie name
   * @return the cookie value, or {@code null}
   */
  public String cookie(final String name) {
    return name == null ? null : this.cookies.get(name);
  }

  /**
   * Returns the remote peer socket address, or {@code null} for in-memory
   * connections.
   *
   * @return the remote address, or {@code null}
   */
  public SocketAddress remoteAddress() {
    return this.remoteAddress;
  }

  private static Map<String, List<String>> freezeHeaders(final Map<String, List<String>> source) {
    if (source == null || source.isEmpty()) {
      return Map.of();
    }

    final Map<String, List<String>> merged = new LinkedHashMap<>(source.size());
    for (final Map.Entry<String, List<String>> entry : source.entrySet()) {
      final String name = entry.getKey();
      final List<String> values = entry.getValue();
      if (name == null || values == null || values.isEmpty()) {
        continue;
      }

      String existingKey = null;
      if (merged.containsKey(name)) {
        existingKey = name;
      } else {
        for (final String key : merged.keySet()) {
          if (key.equalsIgnoreCase(name)) {
            existingKey = key;
            break;
          }
        }
      }

      final List<String> target = existingKey != null
        ? merged.get(existingKey)
        : merged.computeIfAbsent(name, ignored -> new ArrayList<>(values.size()));
      for (final String value : values) {
        if (value != null) {
          target.add(value);
        }
      }
    }

    return freezeMultiMap(merged);
  }

  private static Map<String, List<String>> freezeMultiMap(final Map<String, List<String>> source) {
    if (source == null || source.isEmpty()) {
      return Map.of();
    }

    final Map<String, List<String>> copy = new LinkedHashMap<>(source.size());
    for (final Map.Entry<String, List<String>> entry : source.entrySet()) {
      if (entry.getKey() == null || entry.getValue() == null || entry.getValue().isEmpty()) {
        continue;
      }
      copy.put(entry.getKey(), List.copyOf(entry.getValue()));
    }

    return copy.isEmpty() ? Map.of() : Collections.unmodifiableMap(copy);
  }

  private static Map<String, String> freezeCookies(final Map<String, String> source) {
    if (source == null || source.isEmpty()) {
      return Map.of();
    }

    final Map<String, String> copy = new LinkedHashMap<>(source.size());
    for (final Map.Entry<String, String> entry : source.entrySet()) {
      if (entry.getKey() != null && entry.getValue() != null) {
        copy.put(entry.getKey(), entry.getValue());
      }
    }

    return copy.isEmpty() ? Map.of() : Collections.unmodifiableMap(copy);
  }

  private static Map<String, List<String>> parseQueryParameters(final String uri) {
    final int question = uri.indexOf('?');
    if (question < 0 || question + 1 >= uri.length()) {
      return Map.of();
    }

    final int hash = uri.indexOf('#', question + 1);
    final String rawQuery = hash >= 0 ? uri.substring(question + 1, hash) : uri.substring(question + 1);
    if (rawQuery.isEmpty()) {
      return Map.of();
    }

    final Map<String, List<String>> parsed = new LinkedHashMap<>();
    int start = 0;
    final int length = rawQuery.length();
    while (start <= length) {
      int end = rawQuery.indexOf('&', start);
      if (end < 0) {
        end = length;
      }

      if (end > start) {
        final String pair = rawQuery.substring(start, end);
        final int eq = pair.indexOf('=');
        final String rawKey = eq >= 0 ? pair.substring(0, eq) : pair;
        final String rawValue = eq >= 0 ? pair.substring(eq + 1) : "";
        final String key = decodeQueryComponent(rawKey);
        final String value = decodeQueryComponent(rawValue);
        if (!key.isEmpty()) {
          parsed.computeIfAbsent(key, ignored -> new ArrayList<>(1)).add(value);
        }
      }

      start = end + 1;
    }

    return freezeMultiMap(parsed);
  }

  private static String decodeQueryComponent(final String value) {
    try {
      return URLDecoder.decode(value, StandardCharsets.UTF_8);
    } catch (final IllegalArgumentException malformed) {
      return value;
    }
  }

  private static Map<String, String> parseCookies(final Map<String, List<String>> headers) {
    if (headers.isEmpty()) {
      return Map.of();
    }

    final Map<String, String> parsed = new LinkedHashMap<>();
    for (final Map.Entry<String, List<String>> entry : headers.entrySet()) {
      if (!"Cookie".equalsIgnoreCase(entry.getKey())) {
        continue;
      }

      for (final String headerValue : entry.getValue()) {
        int start = 0;
        final int length = headerValue.length();
        while (start < length) {
          int end = headerValue.indexOf(';', start);
          if (end < 0) {
            end = length;
          }

          int left = start;
          int right = end;
          while (left < right && headerValue.charAt(left) <= ' ') {
            left++;
          }
          while (right > left && headerValue.charAt(right - 1) <= ' ') {
            right--;
          }

          final int eq = headerValue.indexOf('=', left);
          if (eq > left && eq < right) {
            final String name = headerValue.substring(left, eq).trim();
            final String val = headerValue.substring(eq + 1, right).trim();
            if (!name.isEmpty()) {
              parsed.putIfAbsent(name, val);
            }
          }

          start = end + 1;
        }
      }
    }

    return parsed.isEmpty() ? Map.of() : Collections.unmodifiableMap(parsed);
  }
}
