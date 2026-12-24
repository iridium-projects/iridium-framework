package cc.asylum.iridium.web.config;

import cc.asylum.iridium.config.ConfigurationProperties;
import cc.asylum.iridium.config.Default;

/**
 * Configuration properties for the embedded HTTP server under
 * {@code iridium.server}.
 *
 * @param host the bind host
 * @param port the TCP listen port
 * @param offloadAll whether every handler is dispatched to a virtual thread;
 *                   when {@code false}, bodyless handlers run inline on the IO thread and
 *                   body-reading handlers are dispatched to virtual threads
 */
@ConfigurationProperties("iridium.server")
public record WebServerConfig(
  @Default("0.0.0.0") String host,
  @Default("8080") int port,
  @Default("false") boolean offloadAll
) {

  public static final String DEFAULT_HOST = "0.0.0.0";
  public static final int DEFAULT_PORT = 8080;
  public static final boolean DEFAULT_OFFLOAD_ALL = false;

  /**
   * Returns a configuration instance populated with the framework defaults.
   *
   * @return the default web server configuration
   */
  public static WebServerConfig defaults() {
    return new WebServerConfig(DEFAULT_HOST, DEFAULT_PORT, DEFAULT_OFFLOAD_ALL);
  }
}
