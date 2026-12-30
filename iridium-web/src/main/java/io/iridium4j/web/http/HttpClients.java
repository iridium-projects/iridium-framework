package io.iridium4j.web.http;

import io.iridium4j.core.annotation.Internal;
import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.config.ConfigLookup;
import io.iridium4j.core.result.Result;
import io.iridium4j.core.util.HttpHeaderUtils;
import io.iridium4j.core.util.StringUtils;
import io.iridium4j.serialization.Serializers;
import io.iridium4j.web.webserver.WebServer;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Runtime support methods invoked by generated HTTP clients.
 */
@Internal
public final class HttpClients {

  private static final char[] HEX = "0123456789ABCDEF".toCharArray();

  private HttpClients() {
  }

  /**
   * Resolves {@code ${key:default}} configuration placeholders in an HTTP
   * client base URL against the process-wide {@link BeanPool}.
   *
   * @param baseUrl the raw base URL (possibly containing placeholders)
   * @return the resolved base URL
   */
  public static String resolveBaseUrl(final String baseUrl) {
    if (baseUrl == null || !baseUrl.contains("${")) {
      return baseUrl;
    }
    return ConfigLookup.resolvePlaceholders(BeanPool.instance(), baseUrl);
  }

  /**
   * Performs an HTTP exchange through the loaded {@link WebServer}.
   *
   * @param baseUrl     the base URL
   * @param method      the HTTP method
   * @param path        the request path
   * @param contentType the content type, possibly {@code null}
   * @param body        the request body, possibly {@code null}
   * @return the response body
   */
  public static byte[] exchange(
    final String baseUrl,
    final String method,
    final String path,
    final String contentType,
    final byte[] body
  ) {
    return WebServer.load().exchange(resolveBaseUrl(baseUrl), method, path, contentType, body);
  }

  /**
   * Performs an HTTP exchange with custom headers through the loaded
   * {@link WebServer}.
   *
   * @param baseUrl     the base URL
   * @param method      the HTTP method
   * @param path        the request path
   * @param headers     optional request headers, possibly {@code null} or empty
   * @param contentType the content type, possibly {@code null}
   * @param body        the request body, possibly {@code null}
   * @return the response body
   */
  public static byte[] exchange(
    final String baseUrl,
    final String method,
    final String path,
    final Map<String, List<String>> headers,
    final String contentType,
    final byte[] body
  ) {
    return WebServer.load().exchange(
      resolveBaseUrl(baseUrl),
      method,
      path,
      headers == null ? Map.of() : headers,
      contentType,
      body
    );
  }

  /**
   * Encodes a request body: {@code byte[]} passes through unchanged and other
   * values are serialized as JSON. {@link Optional} values are unwrapped before
   * encoding.
   *
   * @param body the body to encode
   * @return the encoded bytes, or {@code null} when {@code body} is null or empty
   */
  public static byte[] bytes(final Object body) {
    final Object unwrapped = unwrapOptional(body);
    return switch (unwrapped) {
      case null -> null;
      case final byte[] raw -> raw;
      default -> value(Serializers.json().serializeBytes(unwrapped));
    };
  }

  /**
   * Deserializes a JSON response body.
   *
   * @param body the response bytes
   * @param type the target type
   * @param <T>  the target type
   * @return the deserialized value, or {@code null} for an empty body
   */
  public static <T> T json(final byte[] body, final Class<T> type) {
    if (body == null || body.length == 0) {
      return null;
    }

    return value(Serializers.json().deserialize(body, type));
  }

  /**
   * Decodes a response body as UTF-8 text.
   *
   * @param body the response bytes
   * @return the decoded text
   */
  public static String text(final byte[] body) {
    return StringUtils.utf8(body);
  }

  /**
   * Encodes a single URI path segment per RFC 3986, percent-encoding every
   * UTF-8 byte outside the {@code unreserved} character set as uppercase
   * {@code %XX}.
   *
   * <p>Rejects {@code null}, empty values, {@code "."}, and {@code ".."} to
   * prevent path traversal and URI injection.
   *
   * @param value the path variable value (may be an {@link Optional})
   * @return the encoded path segment
   * @throws IllegalArgumentException if the value is null, empty, {@code "."}, or {@code ".."}
   */
  public static String pathSegment(final Object value) {
    final Object unwrapped = unwrapOptional(value);
    if (unwrapped == null) {
      throw new IllegalArgumentException("Path segment must not be null");
    }

    final String text = String.valueOf(unwrapped);
    if (text.isEmpty() || ".".equals(text) || "..".equals(text)) {
      throw new IllegalArgumentException("Invalid path segment: '" + text + "'");
    }

    final byte[] utf8 = text.getBytes(StandardCharsets.UTF_8);
    final StringBuilder encoded = new StringBuilder(utf8.length);
    for (final byte b : utf8) {
      final int unsigned = b & 0xFF;
      if (isUnreserved(unsigned)) {
        encoded.append((char) unsigned);
      } else {
        encoded.append('%');
        encoded.append(HEX[(unsigned >>> 4) & 0x0F]);
        encoded.append(HEX[unsigned & 0x0F]);
      }
    }

    return encoded.toString();
  }

  /**
   * URL-encodes a value for use in a query string, unwrapping {@link Optional}.
   *
   * @param value the value to encode
   * @return the encoded value, or an empty string when {@code value} is null or empty
   */
  public static String query(final Object value) {
    final Object unwrapped = unwrapOptional(value);
    if (unwrapped == null) {
      return "";
    }

    return URLEncoder.encode(String.valueOf(unwrapped), StandardCharsets.UTF_8);
  }

  /**
   * Appends a single query parameter to {@code path} if {@code value} is
   * non-null (after unwrapping {@link Optional}). Iterables emit one entry per
   * non-null element.
   *
   * @param path  the mutable path builder
   * @param name  the query parameter name
   * @param value the parameter value, possibly {@code null} or {@link Optional}
   */
  public static void queryParam(final StringBuilder path, final String name, final Object value) {
    final Object unwrapped = unwrapOptional(value);
    if (unwrapped == null) {
      return;
    }

    if (unwrapped instanceof final Iterable<?> items) {
      for (final Object item : items) {
        queryParam(path, name, item);
      }
      return;
    }

    path.append(path.indexOf("?") >= 0 ? '&' : '?');
    path.append(URLEncoder.encode(name, StandardCharsets.UTF_8));
    path.append('=');
    path.append(URLEncoder.encode(String.valueOf(unwrapped), StandardCharsets.UTF_8));
  }

  /**
   * Appends alternating {@code name, value} query parameters to
   * {@code basePath}, omitting any parameter whose value is {@code null} or
   * {@link Optional#empty()}.
   *
   * @param basePath       the base request path
   * @param nameValuePairs alternating parameter names and values
   * @return the path with encoded non-null query parameters appended
   */
  public static String withQuery(final String basePath, final Object... nameValuePairs) {
    if (nameValuePairs == null || nameValuePairs.length == 0) {
      return basePath;
    }
    if ((nameValuePairs.length & 1) != 0) {
      throw new IllegalArgumentException("Query parameters must be supplied as name/value pairs");
    }

    final StringBuilder path = new StringBuilder(basePath);
    for (int i = 0; i < nameValuePairs.length; i += 2) {
      queryParam(path, String.valueOf(nameValuePairs[i]), nameValuePairs[i + 1]);
    }

    return path.toString();
  }

  /**
   * Creates a mutable ordered map for building outbound client headers.
   *
   * @return an empty header map
   */
  public static Map<String, List<String>> newHeaders() {
    return new LinkedHashMap<>();
  }

  /**
   * Builds a validated header map from alternating {@code name, value} pairs,
   * omitting {@code null} and {@link Optional#empty()} values.
   *
   * @param nameValuePairs alternating header names and values
   * @return the populated header map
   */
  public static Map<String, List<String>> headers(final Object... nameValuePairs) {
    final Map<String, List<String>> map = newHeaders();
    if (nameValuePairs == null || nameValuePairs.length == 0) {
      return map;
    }
    if ((nameValuePairs.length & 1) != 0) {
      throw new IllegalArgumentException("Headers must be supplied as name/value pairs");
    }

    for (int i = 0; i < nameValuePairs.length; i += 2) {
      addHeader(map, String.valueOf(nameValuePairs[i]), nameValuePairs[i + 1]);
    }

    return map;
  }

  /**
   * Validates and adds a header to {@code headers}, omitting {@code null} or
   * {@link Optional#empty()} values.
   *
   * @param headers the target header map
   * @param name    the header name
   * @param value   the header value, possibly {@code null} or {@link Optional}
   */
  public static void addHeader(
    final Map<String, List<String>> headers,
    final String name,
    final Object value
  ) {
    HttpHeaderUtils.validateHeaderName(name);
    final Object unwrapped = unwrapOptional(value);
    if (unwrapped == null) {
      return;
    }

    if (unwrapped instanceof final Iterable<?> items) {
      for (final Object item : items) {
        addHeader(headers, name, item);
      }
      return;
    }

    final String text = HttpHeaderUtils.validateHeaderValue(String.valueOf(unwrapped));
    final String existingKey = findHeaderKeyIgnoreCase(headers, name);
    final String key = existingKey != null ? existingKey : name;
    headers.computeIfAbsent(key, ignored -> new ArrayList<>()).add(text);
  }

  /**
   * Validates a cookie name/value pair and joins it into the {@code Cookie}
   * request header, omitting {@code null} or {@link Optional#empty()} values.
   *
   * @param headers the target header map
   * @param name    the cookie name
   * @param value   the cookie value, possibly {@code null} or {@link Optional}
   */
  public static void addCookie(
    final Map<String, List<String>> headers,
    final String name,
    final Object value
  ) {
    HttpHeaderUtils.validateHeaderName(name);
    final Object unwrapped = unwrapOptional(value);
    if (unwrapped == null) {
      return;
    }

    final String text = validateCookieValue(String.valueOf(unwrapped));
    final String pair = name + "=" + text;
    final String existingKey = findHeaderKeyIgnoreCase(headers, "Cookie");
    if (existingKey != null) {
      final List<String> existing = headers.get(existingKey);
      if (!existing.isEmpty()) {
        existing.set(0, existing.getFirst() + "; " + pair);
        return;
      }
      existing.add(pair);
      return;
    }

    final List<String> list = new ArrayList<>(1);
    list.add(pair);
    headers.put("Cookie", list);
  }

  /**
   * Resolves the content type for a body, preferring an explicitly declared
   * value. {@link Optional} bodies are unwrapped before inferring type.
   *
   * @param declared the declared content type, possibly blank
   * @param body     the request body
   * @return the resolved content type, or {@code null} when there is no body
   */
  public static String contentTypeOf(final String declared, final Object body) {
    if (!StringUtils.blank(declared)) {
      return declared;
    }

    final Object unwrapped = unwrapOptional(body);
    return switch (unwrapped) {
      case null -> null;
      case final byte[] _ -> "application/octet-stream";
      case final String _ -> "text/plain; charset=utf-8";
      default -> "application/json";
    };
  }

  private static Object unwrapOptional(final Object value) {
    if (value instanceof final Optional<?> optional) {
      return optional.orElse(null);
    }
    return value;
  }

  private static boolean isUnreserved(final int b) {
    return (b >= 'A' && b <= 'Z')
      || (b >= 'a' && b <= 'z')
      || (b >= '0' && b <= '9')
      || b == '-'
      || b == '.'
      || b == '_'
      || b == '~';
  }

  private static String validateCookieValue(final String value) {
    HttpHeaderUtils.validateHeaderValue(value);
    for (int i = 0; i < value.length(); i++) {
      final char ch = value.charAt(i);
      if (ch == ';' || ch == '\t' || ch < 0x20 || ch == 0x7F || ch > 0xFF) {
        throw new IllegalArgumentException(
          "Invalid HTTP cookie value: illegal character 0x" + Integer.toHexString(ch) + " at index " + i
        );
      }
    }
    return value;
  }

  private static String findHeaderKeyIgnoreCase(final Map<String, List<String>> headers, final String name) {
    if (headers.containsKey(name)) {
      return name;
    }
    for (final String key : headers.keySet()) {
      if (key.equalsIgnoreCase(name)) {
        return key;
      }
    }
    return null;
  }

  private static <T> T value(final Result<T, Exception> result) {
    return result.unwrapOrElse(error -> {
      if (error instanceof final RuntimeException runtime) {
        throw runtime;
      }
      throw new IllegalStateException("Unable to serialize json", error);
    });
  }
}
