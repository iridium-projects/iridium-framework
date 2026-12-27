package io.iridium4j.config;

import io.iridium4j.core.component.Inject;
import io.iridium4j.core.util.StringUtils;
import io.iridium4j.utils.WebSocketUtils;
import io.iridium4j.validation.annotation.Nullable;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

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
  private final List<String> allowedOrigins;
  private final Set<String> normalizedAllowedOrigins;
  private final boolean wildcardOriginAllowed;
  private final boolean nullOriginAllowed;
  private volatile int boundPort;

  /**
   * Creates a WebSocket configuration instance without origin restrictions.
   *
   * @param host         the server bind host and fallback target host for the client
   * @param port         the server listen port ({@code 0} selects an ephemeral port)
   * @param maxFrameSize maximum aggregated WebSocket frame payload length in bytes
   * @param clientUrl    optional default target URL for outbound client connections
   */
  public WebSocketConfig(
    final String host,
    final int port,
    final int maxFrameSize,
    final String clientUrl
  ) {
    this(host, port, maxFrameSize, clientUrl, List.of());
  }

  /**
   * Creates a WebSocket configuration instance.
   *
   * @param host           the server bind host and fallback target host for the client
   * @param port           the server listen port ({@code 0} selects an ephemeral port)
   * @param maxFrameSize   maximum aggregated WebSocket frame payload length in bytes
   * @param clientUrl      optional default target URL for outbound client connections
   * @param allowedOrigins optional list of permitted HTTP {@code Origin} values
   *                       for browser WebSocket upgrades; empty permits all origins
   */
  @Inject
  public WebSocketConfig(
    @Default("0.0.0.0") final String host,
    @Default("8081") final int port,
    @Default("65536") final int maxFrameSize,
    @Nullable @Value("${iridium.ws.client.url}") final String clientUrl,
    @Nullable final List<String> allowedOrigins
  ) {
    this.host = host;
    this.configuredPort = port;
    this.maxFrameSize = Math.max(MIN_MAX_FRAME_SIZE, maxFrameSize);
    this.clientUrl = clientUrl;
    this.boundPort = port;

    final List<String> cleaned = new ArrayList<>();
    final Set<String> normalized = new LinkedHashSet<>();
    boolean wildcard = false;
    boolean allowNull = false;

    if (allowedOrigins != null) {
      for (final String entry : allowedOrigins) {
        if (entry == null) {
          continue;
        }
        final String trimmed = entry.trim();
        if (trimmed.isEmpty()) {
          continue;
        }
        cleaned.add(trimmed);
        if ("*".equals(trimmed)) {
          wildcard = true;
        } else if ("null".equalsIgnoreCase(trimmed)) {
          allowNull = true;
        } else {
          final String canonical = this.normalizeOrigin(trimmed);
          if (canonical != null) {
            normalized.add(canonical);
          }
        }
      }
    }

    this.allowedOrigins = List.copyOf(cleaned);
    this.normalizedAllowedOrigins = Set.copyOf(normalized);
    this.wildcardOriginAllowed = wildcard;
    this.nullOriginAllowed = allowNull;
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
   * Returns the immutable list of configured allowed HTTP {@code Origin}
   * values.
   *
   * @return the allowed origins, empty when unrestricted
   */
  public List<String> allowedOrigins() {
    return this.allowedOrigins;
  }

  /**
   * Reports whether an incoming WebSocket upgrade {@code Origin} header is
   * permitted by {@link #allowedOrigins()}.
   *
   * <p>When {@link #allowedOrigins()} is empty or contains {@code "*"}, all
   * origins are accepted. Otherwise, {@code null}, blank, and {@code "null"}
   * origins (unless explicitly configured) are rejected, and remaining origins
   * are compared after normalizing scheme, ASCII-lowercased host, and effective
   * default port.
   *
   * @param origin the incoming {@code Origin} header value, possibly {@code null}
   * @return {@code true} if the origin is allowed
   */
  public boolean isOriginAllowed(final String origin) {
    if (this.allowedOrigins.isEmpty() || this.wildcardOriginAllowed) {
      return true;
    }

    if (origin == null || origin.isBlank()) {
      return false;
    }

    final String trimmed = origin.trim();
    if ("null".equalsIgnoreCase(trimmed)) {
      return this.nullOriginAllowed;
    }

    final String canonical = this.normalizeOrigin(trimmed);
    return canonical != null && this.normalizedAllowedOrigins.contains(canonical);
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

  private String normalizeOrigin(final String raw) {
    final URI uri;
    try {
      uri = URI.create(raw);
    } catch (final IllegalArgumentException invalid) {
      return null;
    }

    final String scheme = uri.getScheme();
    final String parsedHost = uri.getHost();
    if (scheme == null || parsedHost == null || parsedHost.isBlank()) {
      return null;
    }

    if (uri.getRawUserInfo() != null
      || uri.getRawQuery() != null
      || uri.getRawFragment() != null
      || (uri.getRawPath() != null && !uri.getRawPath().isEmpty())) {
      return null;
    }

    final String lowerScheme = scheme.toLowerCase(Locale.ROOT);
    final String lowerHost = parsedHost.toLowerCase(Locale.ROOT);
    final int effectivePort = uri.getPort() >= 0 ? uri.getPort() : this.defaultPort(lowerScheme);
    return effectivePort >= 0
      ? lowerScheme + "://" + lowerHost + ":" + effectivePort
      : lowerScheme + "://" + lowerHost;
  }

  private int defaultPort(final String scheme) {
    return switch (scheme) {
      case "http", "ws" -> 80;
      case "https", "wss" -> 443;
      default -> -1;
    };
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
      && Objects.equals(this.clientUrl, that.clientUrl)
      && Objects.equals(this.allowedOrigins, that.allowedOrigins);
  }

  @Override
  public int hashCode() {
    return Objects.hash(
      this.host,
      this.configuredPort,
      this.boundPort,
      this.maxFrameSize,
      this.clientUrl,
      this.allowedOrigins
    );
  }

  @Override
  public String toString() {
    return "WebSocketConfig[host=" + this.host
      + ", port=" + this.boundPort
      + ", configuredPort=" + this.configuredPort
      + ", maxFrameSize=" + this.maxFrameSize
      + ", clientUrl=" + this.clientUrl
      + ", allowedOrigins=" + this.allowedOrigins + "]";
  }
}
