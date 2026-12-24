package cc.asylum.iridium.utils;

import cc.asylum.iridium.core.util.StringUtils;

import java.net.URI;
import java.util.Locale;

/**
 * Helpers for parsing WebSocket URLs.
 */
public final class WebSocketUtils {

  /**
   * Parses a raw URL string into a WebSocket URI.
   * <p>
   * The URL must use either the {@code ws://} or {@code wss://} scheme
   * and contain a valid host.
   *
   * @param rawUrl the raw WebSocket URL to parse
   * @return the parsed WebSocket URI
   * @throws IllegalArgumentException if the URL is malformed, does not specify
   *                                  a scheme, uses an unsupported scheme, or
   *                                  does not contain a valid host
   */
  public static URI parseUri(final String rawUrl) {
    final URI uri = URI.create(rawUrl);
    final String scheme = uri.getScheme();
    if (scheme == null) {
      throw new IllegalArgumentException("WebSocket URL must include ws:// or wss:// scheme: " + rawUrl);
    }

    final String lower = scheme.toLowerCase(Locale.ROOT);
    if (!"ws".equals(lower) && !"wss".equals(lower)) {
      throw new IllegalArgumentException("Unsupported WebSocket URL scheme '" + scheme + "': " + rawUrl);
    }

    if (StringUtils.blank(uri.getHost())) {
      throw new IllegalArgumentException("WebSocket URL must include a host: " + rawUrl);
    }

    return uri;
  }

  /**
   * Checks whether the given host represents a wildcard address.
   * <p>
   * The following addresses are recognized as wildcard hosts:
   * <ul>
   *   <li>{@code 0.0.0.0} (IPv4)</li>
   *   <li>{@code ::} (IPv6)</li>
   *   <li>{@code [::]} (bracketed IPv6)</li>
   * </ul>
   *
   * @param host the host address to check
   * @return {@code true} if the host is a recognized wildcard address,
   *         {@code false} otherwise
   */
  public static boolean isWildcardHost(final String host) {
    return "0.0.0.0".equals(host) || "::".equals(host) || "[::]".equals(host);
  }
}
