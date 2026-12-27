package io.iridium4j.web.config;

import io.iridium4j.config.ConfigurationProperties;
import io.iridium4j.config.Default;
import io.iridium4j.core.util.StringUtils;

import java.util.Objects;

/**
 * Configuration properties for the embedded HTTP server under
 * {@code iridium.server}.
 *
 * <p>When configured with ephemeral port {@code 0}, {@link #port()} updates to
 * the actual bound TCP port once {@link io.iridium4j.web.webserver.WebServerLifecycle}
 * starts the server, while {@link #configuredPort()} preserves the originally
 * configured value.
 */
@ConfigurationProperties("iridium.server")
public final class WebServerConfig {

  private final String host;
  private final int configuredPort;
  private final boolean offloadAll;
  private volatile int boundPort;

  /**
   * Creates a web server configuration instance.
   *
   * @param host       the bind host
   * @param port       the TCP listen port ({@code 0} selects an ephemeral port)
   * @param offloadAll whether every handler is dispatched to a virtual thread;
   *                   when {@code false}, bodyless handlers run inline on the IO
   *                   thread and body-reading handlers are dispatched to virtual
   *                   threads
   */
  public WebServerConfig(
      @Default("0.0.0.0") final String host,
      @Default("8080") final int port,
      @Default("false") final boolean offloadAll
  ) {
    this.host = host;
    this.configuredPort = port;
    this.offloadAll = offloadAll;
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
   * Returns whether every handler is dispatched to a virtual thread.
   *
   * @return {@code true} to offload all handlers
   */
  public boolean offloadAll() {
    return this.offloadAll;
  }

  /**
   * Returns a connectable HTTP base URL for this server (e.g.
   * {@code http://127.0.0.1:45678}), mapping blank or wildcard bind hosts
   * ({@code 0.0.0.0}, {@code ::}, {@code [::]}) to {@code 127.0.0.1}.
   *
   * @return the base HTTP URL without a trailing slash
   */
  public String baseUrl() {
    final String connectHost = resolveConnectHost(this.host);
    return "http://" + connectHost + ":" + this.boundPort;
  }

  /**
   * Updates the runtime bound port after the server binds its socket. Intended
   * for {@link io.iridium4j.web.webserver.WebServerLifecycle}.
   *
   * @param actualPort the actual bound port, or negative to fall back to
   *                   {@link #configuredPort()}
   */
  public void bindPort(final int actualPort) {
    this.boundPort = actualPort >= 0 ? actualPort : this.configuredPort;
  }

  /**
   * Resets {@link #port()} back to {@link #configuredPort()} after shutdown.
   * Intended for {@link io.iridium4j.web.webserver.WebServerLifecycle}.
   */
  public void resetPort() {
    this.boundPort = this.configuredPort;
  }

  private static String resolveConnectHost(final String rawHost) {
    if (StringUtils.blank(rawHost)) {
      return "127.0.0.1";
    }
    final String trimmed = rawHost.trim();
    if ("0.0.0.0".equals(trimmed) || "::".equals(trimmed) || "[::]".equals(trimmed)) {
      return "127.0.0.1";
    }
    return trimmed;
  }

  @Override
  public boolean equals(final Object other) {
    if (this == other) {
      return true;
    }
    if (!(other instanceof final WebServerConfig that)) {
      return false;
    }
    return this.boundPort == that.boundPort
        && this.configuredPort == that.configuredPort
        && this.offloadAll == that.offloadAll
        && Objects.equals(this.host, that.host);
  }

  @Override
  public int hashCode() {
    return Objects.hash(this.host, this.configuredPort, this.boundPort, this.offloadAll);
  }

  @Override
  public String toString() {
    return "WebServerConfig[host=" + this.host
        + ", port=" + this.boundPort
        + ", configuredPort=" + this.configuredPort
        + ", offloadAll=" + this.offloadAll + "]";
  }
}
