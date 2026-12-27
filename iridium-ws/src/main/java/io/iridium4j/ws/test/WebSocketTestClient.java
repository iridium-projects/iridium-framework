package io.iridium4j.ws.test;

import io.iridium4j.config.WebSocketConfig;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * WebSocket test client backed by JDK {@link HttpClient#newWebSocketBuilder()}.
 */
public final class WebSocketTestClient {

  private final Supplier<String> baseUrlSupplier;
  private final HttpClient httpClient;

  /**
   * Creates a WebSocket test client whose target base URL is read dynamically
   * from {@link WebSocketConfig#baseUrl()} on each connection (so ephemeral
   * port {@code 0} resolves automatically once the server starts).
   *
   * @param config the bound WebSocket configuration
   */
  public WebSocketTestClient(final WebSocketConfig config) {
    Objects.requireNonNull(config, "config must not be null");
    this.baseUrlSupplier = () -> this.stripTrailingSlash(config.baseUrl());
    this.httpClient = HttpClient.newBuilder()
      .connectTimeout(Duration.ofSeconds(10))
      .build();
  }

  /**
   * Creates a WebSocket test client targeting {@code baseUrl} (e.g.
   * {@code ws://127.0.0.1:45679}).
   *
   * @param baseUrl base WebSocket URL
   */
  public WebSocketTestClient(final String baseUrl) {
    Objects.requireNonNull(baseUrl, "baseUrl must not be null");
    final String normalized = this.stripTrailingSlash(baseUrl);
    this.baseUrlSupplier = () -> normalized;
    this.httpClient = HttpClient.newBuilder()
      .connectTimeout(Duration.ofSeconds(10))
      .build();
  }

  /**
   * Returns the resolved base WebSocket URL.
   *
   * @return the base URL
   */
  public String baseUrl() {
    return this.baseUrlSupplier.get();
  }

  /**
   * Connects to {@code path} without requesting a subprotocol.
   *
   * @param path endpoint path (e.g. {@code /chat})
   * @return the connected session
   */
  public WebSocketTestSession connect(final String path) {
    return this.connect(path, null, Map.of());
  }

  /**
   * Connects to {@code path} with an optional WebSocket subprotocol.
   *
   * @param path        endpoint path
   * @param subprotocol optional subprotocol header value
   * @return the connected session
   */
  public WebSocketTestSession connect(final String path, final String subprotocol) {
    return this.connect(path, subprotocol, Map.of());
  }

  /**
   * Connects to {@code path} with an optional WebSocket subprotocol and custom
   * HTTP upgrade headers (such as {@code Origin}, {@code Cookie}, or
   * {@code Authorization}).
   *
   * @param path        endpoint path
   * @param subprotocol optional subprotocol header value
   * @param headers     optional custom HTTP upgrade headers
   * @return the connected session
   */
  public WebSocketTestSession connect(
    final String path,
    final String subprotocol,
    final Map<String, String> headers
  ) {
    Objects.requireNonNull(path, "path must not be null");
    final String normalizedPath = path.startsWith("/") ? path : "/" + path;
    final URI uri = URI.create(this.baseUrlSupplier.get() + normalizedPath);
    final WebSocketTestSession.BufferingListener listener = new WebSocketTestSession.BufferingListener();
    final WebSocket.Builder builder = this.httpClient.newWebSocketBuilder()
      .connectTimeout(Duration.ofSeconds(10));
    if (subprotocol != null && !subprotocol.isBlank()) {
      builder.subprotocols(subprotocol);
    }
    if (headers != null) {
      headers.forEach((name, value) -> {
        if (name != null && value != null) {
          builder.header(name, value);
        }
      });
    }

    final WebSocket socket = builder.buildAsync(uri, listener).join();
    final String negotiated = socket.getSubprotocol();
    return new WebSocketTestSession(
      socket,
      negotiated == null || negotiated.isBlank() ? subprotocol : negotiated,
      listener.messages,
      listener.closed
    );
  }

  private String stripTrailingSlash(final String url) {
    return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
  }
}
