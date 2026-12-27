package io.iridium4j.web.webserver;

import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.util.ServiceUtils;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Service-provider interface implemented by concrete HTTP servers.
 */
public interface WebServer {

  /**
   * Starts the server.
   *
   * @param port the TCP port to listen on
   * @param host the interface to bind, or {@code null} for the default
   */
  void start(final int port, final String host);

  /**
   * Returns the bound local TCP port, or {@code -1} when the server is not
   * running.
   *
   * @return the bound port, or {@code -1}
   */
  default int port() {
    return -1;
  }

  /**
   * Stops the server and releases its listening resources.
   */
  default void stop() {
  }

  /**
   * Loads the generated routes into the server using the process-wide
   * {@link BeanPool#instance()}.
   */
  void registerRoutes();

  /**
   * Loads the generated routes into the server against the supplied
   * {@link BeanPool}.
   *
   * @param pool the bean pool supplying routes, controllers, and views
   */
  default void registerRoutes(final BeanPool pool) {
    this.registerRoutes();
  }

  /**
   * Performs an outbound HTTP exchange.
   *
   * @param baseUrl the base URL
   * @param method the HTTP method
   * @param path the request path
   * @param contentType the content type, possibly {@code null}
   * @param body the request body, possibly {@code null}
   * @return the response body
   */
  byte[] exchange(
      final String baseUrl,
      final String method,
      final String path,
      final String contentType,
      final byte[] body);

  /**
   * Performs an outbound HTTP exchange with optional custom request headers.
   *
   * @param baseUrl     the base URL
   * @param method      the HTTP method
   * @param path        the request path
   * @param headers     optional request headers, possibly {@code null} or empty
   * @param contentType the content type, possibly {@code null}
   * @param body        the request body, possibly {@code null}
   * @return the response body
   */
  default byte[] exchange(
      final String baseUrl,
      final String method,
      final String path,
      final Map<String, List<String>> headers,
      final String contentType,
      final byte[] body
  ) {
    return this.exchange(baseUrl, method, path, contentType, body);
  }

  /**
   * Finds the active {@link WebServer} bean in {@link BeanPool#instance()} or
   * the first implementation discovered via {@link java.util.ServiceLoader}.
   *
   * @return the discovered server, or empty when none is available
   */
  static Optional<WebServer> find() {
    return find(BeanPool.instance());
  }

  /**
   * Finds the active {@link WebServer} bean in {@code pool} or the first
   * implementation discovered via {@link java.util.ServiceLoader}.
   *
   * @param pool the bean pool to search
   * @return the discovered server, or empty when none is available
   */
  static Optional<WebServer> find(final BeanPool pool) {
    final Optional<WebServer> bean = pool == null ? Optional.empty() : pool.find(WebServer.class);
    return bean.isPresent() ? bean : Loaded.SERVER;
  }

  /**
   * Reports whether a {@link WebServer} implementation is available in
   * {@code pool} (without instantiating lazy bean factories) or via
   * {@link java.util.ServiceLoader}.
   *
   * @param pool the bean pool to inspect
   * @return {@code true} when a server implementation is present
   */
  static boolean isPresent(final BeanPool pool) {
    return (pool != null && pool.findDefinition(WebServer.class).isPresent()) || Loaded.SERVER.isPresent();
  }

  /**
   * Returns the single {@link WebServer} implementation on the classpath,
   * loading it on first use.
   *
   * @return the loaded server
   * @throws IllegalStateException if no implementation is available
   */
  static WebServer load() {
    return find().orElseThrow(() -> new IllegalStateException("No WebServer implementation on classpath"));
  }

  /**
   * Holder for the lazily loaded server implementation.
   */
  final class Loaded {
    private static final Optional<WebServer> SERVER = ServiceUtils.findFirst(WebServer.class);

    private Loaded() {
    }
  }
}
