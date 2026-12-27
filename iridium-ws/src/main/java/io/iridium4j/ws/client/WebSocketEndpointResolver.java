package io.iridium4j.ws.client;

import io.iridium4j.config.WebSocketConfig;
import io.iridium4j.core.component.Component;
import io.iridium4j.core.util.PathUtils;
import io.iridium4j.core.util.StringUtils;
import io.iridium4j.utils.WebSocketUtils;
import lombok.NonNull;

import java.net.URI;
import java.util.Locale;

/**
 * Resolves outbound WebSocket target endpoints from explicit URLs or the
 * injected {@link WebSocketConfig}.
 */
@Component
public final class WebSocketEndpointResolver {

  private static final String DEFAULT_HOST = "127.0.0.1";

  private final WebSocketConfig config;

  /**
   * Creates a resolver backed by the given WebSocket configuration.
   *
   * @param config the bound WebSocket configuration
   */
  public WebSocketEndpointResolver(final @NonNull WebSocketConfig config) {
    this.config = config;
  }

  /**
   * Resolves a raw URL into a validated {@link WebSocketTargetEndpoint},
   * falling back to configured defaults when {@code url} is {@code null} or
   * blank.
   *
   * @param url the explicit target URL, or {@code null}/blank for defaults
   * @return the resolved target endpoint
   */
  public WebSocketTargetEndpoint resolve(final String url) {
    final URI uri = WebSocketUtils.parseUri(this.resolveUrl(url));
    final boolean secure = "wss".equals(uri.getScheme().toLowerCase(Locale.ROOT));
    final int port = uri.getPort() > 0 ? uri.getPort() : (secure ? 443 : 80);
    return new WebSocketTargetEndpoint(uri, uri.getHost(), port, PathUtils.normalize(uri.getRawPath()), secure);
  }

  private String resolveUrl(final String url) {
    if (!StringUtils.blank(url)) {
      return url.trim();
    }

    final String configured = this.config.clientUrl();
    if (!StringUtils.blank(configured)) {
      return configured.trim();
    }

    final String rawHost = StringUtils.firstNonBlank(this.config.host(), DEFAULT_HOST);
    final String host = WebSocketUtils.isWildcardHost(rawHost) ? DEFAULT_HOST : rawHost;
    final int port = this.config.port();
    if (port <= 0) {
      throw new IllegalStateException(
          "Cannot resolve default WebSocket URL: server port is not bound ("
              + port
              + "); start the WebSocket server, configure iridium.ws.client.url, or pass an explicit ws:// URL");
    }

    return String.format("ws://%s:%s/", host, port);
  }
}
