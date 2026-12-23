package cc.asylum.iridium.web.http;

import cc.asylum.iridium.core.annotation.Internal;
import cc.asylum.iridium.core.result.Result;
import cc.asylum.iridium.core.util.StringUtils;
import cc.asylum.iridium.serialization.Serializers;
import cc.asylum.iridium.web.webserver.WebServer;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Runtime support methods invoked by generated HTTP clients.
 */
@Internal
public final class HttpClients {

  private HttpClients() {
  }

  /**
   * Performs an HTTP exchange through the loaded {@link WebServer}.
   *
   * @param baseUrl the base URL
   * @param method the HTTP method
   * @param path the request path
   * @param contentType the content type, possibly {@code null}
   * @param body the request body, possibly {@code null}
   * @return the response body
   */
  public static byte[] exchange(
      final String baseUrl,
      final String method,
      final String path,
      final String contentType,
      final byte[] body) {
    return WebServer.load().exchange(baseUrl, method, path, contentType, body);
  }

  /**
   * Encodes a request body: {@code byte[]} passes through unchanged and other
   * values are serialized as JSON.
   *
   * @param body the body to encode
   * @return the encoded bytes, or {@code null} when {@code body} is null
   */
  public static byte[] bytes(final Object body) {
    return switch (body) {
      case null -> null;
      case final byte[] raw -> raw;
      default -> value(Serializers.json().serializeBytes(body));
    };
  }

  /**
   * Deserializes a JSON response body.
   *
   * @param body the response bytes
   * @param type the target type
   * @param <T> the target type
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
   * URL-encodes a value for use in a query string.
   *
   * @param value the value to encode
   * @return the encoded value, or an empty string when {@code value} is null
   */
  public static String query(final Object value) {
    if (value == null) {
      return "";
    }

    return URLEncoder.encode(String.valueOf(value), StandardCharsets.UTF_8);
  }

  /**
   * Resolves the content type for a body, preferring an explicitly declared
   * value.
   *
   * @param declared the declared content type, possibly blank
   * @param body the request body
   * @return the resolved content type, or {@code null} when there is no body
   */
  public static String contentTypeOf(final String declared, final Object body) {
    if (!StringUtils.blank(declared)) {
      return declared;
    }

    return switch (body) {
      case null -> null;
      case final byte[] _ -> "application/octet-stream";
      case final String _ -> "text/plain; charset=utf-8";
      default -> "application/json";
    };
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
