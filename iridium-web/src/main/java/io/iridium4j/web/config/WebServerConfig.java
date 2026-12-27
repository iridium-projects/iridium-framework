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

  public static final String DEFAULT_HOST = "0.0.0.0";
  public static final int DEFAULT_PORT = 8080;
  public static final boolean DEFAULT_OFFLOAD_ALL = false;
  public static final int DEFAULT_MAX_HEADER_SIZE = 16_384;
  public static final int DEFAULT_MAX_HEADERS = 100;
  public static final long DEFAULT_MAX_BODY_SIZE = 1_048_576L;
  public static final long DEFAULT_MAX_BUFFERED_BODY_BYTES = 33_554_432L;
  public static final int DEFAULT_REQUEST_PARSE_TIMEOUT_MS = 10_000;
  public static final int DEFAULT_READ_TIMEOUT_MS = 30_000;
  public static final int DEFAULT_WRITE_TIMEOUT_MS = 30_000;
  public static final int DEFAULT_IDLE_TIMEOUT_MS = 60_000;
  public static final int DEFAULT_MAX_CONNECTIONS = 1_024;
  public static final long DEFAULT_SHUTDOWN_TIMEOUT_MS = 30_000L;
  public static final boolean DEFAULT_EXIT_ON_FATAL_ERROR = true;

  private final String host;
  private final int configuredPort;
  private final boolean offloadAll;
  private final int maxHeaderSize;
  private final int maxHeaders;
  private final long maxBodySize;
  private final long maxBufferedBodyBytes;
  private final int requestParseTimeoutMs;
  private final int readTimeoutMs;
  private final int writeTimeoutMs;
  private final int idleTimeoutMs;
  private final int maxConnections;
  private final long shutdownTimeoutMs;
  private final boolean exitOnFatalError;
  private volatile int boundPort;

  /**
   * Creates a web server configuration instance.
   *
   * @param host                  the bind host
   * @param port                  the TCP listen port ({@code 0} selects an ephemeral port)
   * @param offloadAll            whether every handler is dispatched to a virtual thread
   * @param maxHeaderSize         maximum total HTTP request header block size in bytes
   * @param maxHeaders            maximum number of HTTP headers per request
   * @param maxBodySize           maximum allowed request body size in bytes
   * @param maxBufferedBodyBytes  maximum concurrent buffered request body bytes across in-flight requests
   * @param requestParseTimeoutMs timeout in milliseconds for receiving HTTP request headers
   * @param readTimeoutMs         socket read timeout in milliseconds
   * @param writeTimeoutMs        socket write timeout in milliseconds
   * @param idleTimeoutMs         keep-alive idle connection timeout in milliseconds
   * @param maxConnections        maximum concurrent open connections
   * @param shutdownTimeoutMs     maximum graceful shutdown drain duration in milliseconds
   * @param exitOnFatalError      whether unrecoverable JVM errors on server threads trigger process exit
   */
  public WebServerConfig(
    @Default("0.0.0.0") final String host,
    @Default("8080") final int port,
    @Default("false") final boolean offloadAll,
    @Default("16384") final int maxHeaderSize,
    @Default("100") final int maxHeaders,
    @Default("1048576") final long maxBodySize,
    @Default("33554432") final long maxBufferedBodyBytes,
    @Default("10000") final int requestParseTimeoutMs,
    @Default("30000") final int readTimeoutMs,
    @Default("30000") final int writeTimeoutMs,
    @Default("60000") final int idleTimeoutMs,
    @Default("1024") final int maxConnections,
    @Default("30000") final long shutdownTimeoutMs,
    @Default("true") final boolean exitOnFatalError
  ) {
    if (port < 0 || port > 65_535) {
      throw new IllegalArgumentException("port must be between 0 and 65535, got " + port);
    }

    this.host = host;
    this.configuredPort = port;
    this.offloadAll = offloadAll;
    this.maxHeaderSize = this.requirePositive(maxHeaderSize, "maxHeaderSize");
    this.maxHeaders = this.requirePositive(maxHeaders, "maxHeaders");
    this.maxBodySize = this.requirePositive(maxBodySize, "maxBodySize");
    this.maxBufferedBodyBytes = this.requirePositive(maxBufferedBodyBytes, "maxBufferedBodyBytes");
    this.requestParseTimeoutMs = this.requireNonNegative(requestParseTimeoutMs, "requestParseTimeoutMs");
    this.readTimeoutMs = this.requireNonNegative(readTimeoutMs, "readTimeoutMs");
    this.writeTimeoutMs = this.requireNonNegative(writeTimeoutMs, "writeTimeoutMs");
    this.idleTimeoutMs = this.requireNonNegative(idleTimeoutMs, "idleTimeoutMs");
    this.maxConnections = this.requirePositive(maxConnections, "maxConnections");
    this.shutdownTimeoutMs = this.requireNonNegative(shutdownTimeoutMs, "shutdownTimeoutMs");
    this.exitOnFatalError = exitOnFatalError;
    this.boundPort = port;
  }

  /**
   * Creates a {@link WebServerConfig} with the supplied host, port, and offload
   * setting and default security limits and timeouts.
   *
   * @param host       the bind host
   * @param port       the TCP listen port ({@code 0} selects an ephemeral port)
   * @param offloadAll whether every handler is dispatched to a virtual thread
   * @return the created configuration
   */
  public static WebServerConfig of(final String host, final int port, final boolean offloadAll) {
    return new WebServerConfig(
      host,
      port,
      offloadAll,
      DEFAULT_MAX_HEADER_SIZE,
      DEFAULT_MAX_HEADERS,
      DEFAULT_MAX_BODY_SIZE,
      DEFAULT_MAX_BUFFERED_BODY_BYTES,
      DEFAULT_REQUEST_PARSE_TIMEOUT_MS,
      DEFAULT_READ_TIMEOUT_MS,
      DEFAULT_WRITE_TIMEOUT_MS,
      DEFAULT_IDLE_TIMEOUT_MS,
      DEFAULT_MAX_CONNECTIONS,
      DEFAULT_SHUTDOWN_TIMEOUT_MS,
      DEFAULT_EXIT_ON_FATAL_ERROR
    );
  }

  /**
   * Creates a {@link WebServerConfig} populated with all default settings.
   *
   * @return the default configuration
   */
  public static WebServerConfig defaults() {
    return of(DEFAULT_HOST, DEFAULT_PORT, DEFAULT_OFFLOAD_ALL);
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
   * Returns the maximum HTTP request header size in bytes.
   *
   * @return the maximum header size in bytes
   */
  public int maxHeaderSize() {
    return this.maxHeaderSize;
  }

  /**
   * Returns the maximum number of headers allowed on a single HTTP request.
   *
   * @return the maximum header count
   */
  public int maxHeaders() {
    return this.maxHeaders;
  }

  /**
   * Returns the maximum allowed request body size in bytes.
   *
   * @return the maximum body size in bytes
   */
  public long maxBodySize() {
    return this.maxBodySize;
  }

  /**
   * Returns the maximum total bytes buffered across in-flight request bodies.
   *
   * @return the maximum buffered body bytes
   */
  public long maxBufferedBodyBytes() {
    return this.maxBufferedBodyBytes;
  }

  /**
   * Returns the HTTP request header parse timeout in milliseconds.
   *
   * @return the request parse timeout in milliseconds
   */
  public int requestParseTimeoutMs() {
    return this.requestParseTimeoutMs;
  }

  /**
   * Returns the socket read timeout in milliseconds.
   *
   * @return the read timeout in milliseconds
   */
  public int readTimeoutMs() {
    return this.readTimeoutMs;
  }

  /**
   * Returns the socket write timeout in milliseconds.
   *
   * @return the write timeout in milliseconds
   */
  public int writeTimeoutMs() {
    return this.writeTimeoutMs;
  }

  /**
   * Returns the idle keep-alive connection timeout in milliseconds.
   *
   * @return the idle timeout in milliseconds
   */
  public int idleTimeoutMs() {
    return this.idleTimeoutMs;
  }

  /**
   * Returns the maximum number of concurrent open connections.
   *
   * @return the maximum connection count
   */
  public int maxConnections() {
    return this.maxConnections;
  }

  /**
   * Returns the graceful shutdown drain timeout in milliseconds.
   *
   * @return the shutdown timeout in milliseconds
   */
  public long shutdownTimeoutMs() {
    return this.shutdownTimeoutMs;
  }

  /**
   * Returns whether fatal unrecoverable JVM errors on server threads trigger
   * process exit.
   *
   * @return {@code true} to exit on fatal error
   */
  public boolean exitOnFatalError() {
    return this.exitOnFatalError;
  }

  /**
   * Returns a connectable HTTP base URL for this server (e.g.
   * {@code http://127.0.0.1:45678}), mapping blank or wildcard bind hosts
   * ({@code 0.0.0.0}, {@code ::}, {@code [::]}) to {@code 127.0.0.1}.
   *
   * @return the base HTTP URL without a trailing slash
   */
  public String baseUrl() {
    final String connectHost = this.resolveConnectHost(this.host);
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

  private int requirePositive(final int value, final String name) {
    if (value <= 0) {
      throw new IllegalArgumentException(name + " must be positive, got " + value);
    }
    return value;
  }

  private long requirePositive(final long value, final String name) {
    if (value <= 0L) {
      throw new IllegalArgumentException(name + " must be positive, got " + value);
    }
    return value;
  }

  private int requireNonNegative(final int value, final String name) {
    if (value < 0) {
      throw new IllegalArgumentException(name + " must not be negative, got " + value);
    }
    return value;
  }

  private long requireNonNegative(final long value, final String name) {
    if (value < 0L) {
      throw new IllegalArgumentException(name + " must not be negative, got " + value);
    }
    return value;
  }

  private String resolveConnectHost(final String rawHost) {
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
      && this.maxHeaderSize == that.maxHeaderSize
      && this.maxHeaders == that.maxHeaders
      && this.maxBodySize == that.maxBodySize
      && this.maxBufferedBodyBytes == that.maxBufferedBodyBytes
      && this.requestParseTimeoutMs == that.requestParseTimeoutMs
      && this.readTimeoutMs == that.readTimeoutMs
      && this.writeTimeoutMs == that.writeTimeoutMs
      && this.idleTimeoutMs == that.idleTimeoutMs
      && this.maxConnections == that.maxConnections
      && this.shutdownTimeoutMs == that.shutdownTimeoutMs
      && this.exitOnFatalError == that.exitOnFatalError
      && Objects.equals(this.host, that.host);
  }

  @Override
  public int hashCode() {
    return Objects.hash(
      this.host,
      this.configuredPort,
      this.boundPort,
      this.offloadAll,
      this.maxHeaderSize,
      this.maxHeaders,
      this.maxBodySize,
      this.maxBufferedBodyBytes,
      this.requestParseTimeoutMs,
      this.readTimeoutMs,
      this.writeTimeoutMs,
      this.idleTimeoutMs,
      this.maxConnections,
      this.shutdownTimeoutMs,
      this.exitOnFatalError
    );
  }

  @Override
  public String toString() {
    return "WebServerConfig[host=" + this.host
      + ", port=" + this.boundPort
      + ", configuredPort=" + this.configuredPort
      + ", offloadAll=" + this.offloadAll
      + ", maxHeaderSize=" + this.maxHeaderSize
      + ", maxHeaders=" + this.maxHeaders
      + ", maxBodySize=" + this.maxBodySize
      + ", maxBufferedBodyBytes=" + this.maxBufferedBodyBytes
      + ", requestParseTimeoutMs=" + this.requestParseTimeoutMs
      + ", readTimeoutMs=" + this.readTimeoutMs
      + ", writeTimeoutMs=" + this.writeTimeoutMs
      + ", idleTimeoutMs=" + this.idleTimeoutMs
      + ", maxConnections=" + this.maxConnections
      + ", shutdownTimeoutMs=" + this.shutdownTimeoutMs
      + ", exitOnFatalError=" + this.exitOnFatalError + "]";
  }
}
