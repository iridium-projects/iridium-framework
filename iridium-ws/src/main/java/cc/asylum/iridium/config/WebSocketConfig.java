package cc.asylum.iridium.config;

import cc.asylum.iridium.validation.annotation.Nullable;

/**
 * Configuration properties for WebSocket transports under {@code iridium.ws}.
 *
 * @param host the server bind host and fallback target host for the client
 * @param port the server listen port and fallback target port for the client
 * @param maxFrameSize maximum aggregated WebSocket frame payload length in bytes
 * @param clientUrl optional default target URL for outbound client connections
 */
@ConfigurationProperties("iridium.ws")
public record WebSocketConfig(
  @Default("0.0.0.0") String host,
  @Default("8081") int port,
  @Default("65536") int maxFrameSize,
  @Nullable @Value("${iridium.ws.client.url}") String clientUrl
) {

  public static final String DEFAULT_HOST = "0.0.0.0";
  public static final int DEFAULT_PORT = 8081;
  public static final int DEFAULT_MAX_FRAME_SIZE = 65_536;
  public static final int MIN_MAX_FRAME_SIZE = 1024;

  public WebSocketConfig {
    maxFrameSize = Math.max(MIN_MAX_FRAME_SIZE, maxFrameSize);
  }

  /**
   * Returns a configuration instance populated with the framework defaults.
   *
   * @return the default WebSocket configuration
   */
  public static WebSocketConfig defaults() {
    return new WebSocketConfig(DEFAULT_HOST, DEFAULT_PORT, DEFAULT_MAX_FRAME_SIZE, null);
  }
}
