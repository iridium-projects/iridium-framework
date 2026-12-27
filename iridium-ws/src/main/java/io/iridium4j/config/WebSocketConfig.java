package io.iridium4j.config;

import io.iridium4j.core.util.StringUtils;
import io.iridium4j.utils.WebSocketUtils;
import io.iridium4j.validation.annotation.Nullable;

import java.util.Objects;

/**
 * Configuration properties for WebSocket transports under {@code iridium.ws}.
 *
 * <p>When configured with ephemeral port {@code 0}, {@link #port()} updates to
 * the actual bound TCP port once
 * {@link io.iridium4j.ws.server.WebSocketServerLifecycle} starts the server,
 * while {@link #configuredPort()} preserves the originally configured value.
 */
@ConfigurationProperties("iridium.ws")
public final class WebSocketConfig {

  public static final int MIN_MAX_FRAME_SIZE = 1024;

  private final String host;
  private final int configuredPort;
  private final int maxFrameSize;
  private final String clientUrl;
  private volatile int boundPort;

  /**
   * Creates a WebSocket configuration instance.
   *
   * @param host         the server bind host and fallback target host for the client
   * @param port         the server listen port ({@code 0} selects an ephemeral port)
   * @param maxFrameSize maximum aggregated WebSocket frame payload length in bytes
   * @param clientUrl    optional default target URL for outbound client connections
   */
  public WebSocketConfig(
      @Default("0.0.0.0") final String host,
      @Default("8081") final int port,
      @Default("65536") final int maxFrameSize,
      @Nullable @Value("${iridium.ws.client.url}") final String clientUrl
  ) {
    this.host = host;
    this.configuredPort = port;
    this.maxFrameSize = Math.max(MIN_MAX_FRAME_SIZE, maxFrameSize);
    this.clientUrl = clientUrl;
    this.boundPort = port;
  }

  /**
   * Returns the configured bind host.
   *
   * @return the bind host
   */
  public String host() {
    return this.host;
  }

  /**
   * Returns the active bound TCP port once the server has started, or the
   * configured port before startup / after shutdown.
   *
   * @return the active or configured TCP port
   */
  public int port() {
    return this.boundPort;
  }

  /**
   * Returns the originally configured TCP port (for example {@code 0} when
   * ephemeral port selection was requested).
   *
   * @return the originally configured TCP port
   */
  public int configuredPort() {
    return this.configuredPort;
  }

  /**
   * Returns the maximum aggregated WebSocket frame payload length in bytes.
   *
   * @return the clamped maximum frame size
   */
  public int maxFrameSize() {
    return this.maxFrameSize;
  }

  /**
   * Returns the optional default target URL for outbound client connections.
   *
   * @return the client URL, or {@code null}
   */
  public String clientUrl() {
    return this.clientUrl;
  }

  /**
   * Returns a connectable WebSocket base URL for this server (e.g.
   * {@code ws://127.0.0.1:45679}), mapping blank or wildcard bind hosts to
   * {@code 127.0.0.1}.
   *
   * @return the base WebSocket URL without a trailing slash
   */
  public String baseUrl() {
    final String rawHost = StringUtils.firstNonBlank(this.host, "127.0.0.1");
    final String connectHost = WebSocketUtils.isWildcardHost(rawHost) ? "127.0.0.1" : rawHost.trim();
    return "ws://" + connectHost + ":" + this.boundPort;
  }

  /**
   * Updates the runtime bound port after the server binds its socket. Intended
   * for {@link io.iridium4j.ws.server.WebSocketServerLifecycle}.
   *
   * @param actualPort the actual bound port, or negative to fall back to
   *                   {@link #configuredPort()}
   */
  public void bindPort(final int actualPort) {
    this.boundPort = actualPort >= 0 ? actualPort : this.configuredPort;
  }

  /**
   * Resets {@link #port()} back to {@link #configuredPort()} after shutdown.
   * Intended for {@link io.iridium4j.ws.server.WebSocketServerLifecycle}.
   */
  public void resetPort() {
    this.boundPort = this.configuredPort;
  }

  @Override
  public boolean equals(final Object other) {
    if (this == other) {
      return true;
    }
    if (!(other instanceof final WebSocketConfig that)) {
      return false;
    }
    return this.boundPort == that.boundPort
        && this.configuredPort == that.configuredPort
        && this.maxFrameSize == that.maxFrameSize
        && Objects.equals(this.host, that.host)
        && Objects.equals(this.clientUrl, that.clientUrl);
  }

  @Override
  public int hashCode() {
    return Objects.hash(this.host, this.configuredPort, this.boundPort, this.maxFrameSize, this.clientUrl);
  }

  @Override
  public String toString() {
    return "WebSocketConfig[host=" + this.host
        + ", port=" + this.boundPort
        + ", configuredPort=" + this.configuredPort
        + ", maxFrameSize=" + this.maxFrameSize
        + ", clientUrl=" + this.clientUrl + "]";
  }
}
