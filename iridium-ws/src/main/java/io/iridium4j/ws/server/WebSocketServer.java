package io.iridium4j.ws.server;

import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.ws.WebSocketRouter;
import io.iridium4j.ws.handler.WebSocketHandler;

import java.util.Optional;

/**
 * Pluggable WebSocket server transport.
 *
 * <p>Implementations are discovered with {@link java.util.ServiceLoader} and
 * delegate connection lifecycle events to a {@link WebSocketHandler}.
 */
public interface WebSocketServer {

  /**
   * Starts the server and dispatches connection events to a handler.
   *
   * @param port the TCP port to listen on
   * @param host the bind host, or {@code null} for all interfaces
   * @param handler the lifecycle handler
   */
  void start(int port, String host, WebSocketHandler handler);

  /**
   * Starts the server with a router loaded from the classpath against
   * {@link BeanPool#instance()}.
   *
   * @param port the TCP port to listen on
   * @param host the bind host, or {@code null} for all interfaces
   */
  default void start(final int port, final String host) {
    this.start(port, host, WebSocketRouter.load());
  }

  /**
   * Starts the server with a router loaded from the classpath against
   * {@code pool}.
   *
   * @param port the TCP port to listen on
   * @param host the bind host, or {@code null} for all interfaces
   * @param pool the bean pool supplying WebSocket controllers
   */
  default void start(final int port, final String host, final BeanPool pool) {
    this.start(port, host, WebSocketRouter.load(pool));
  }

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
  void stop();

  /**
   * Finds the active {@link WebSocketServer} bean in {@link BeanPool#instance()}
   * or the first implementation discovered via {@link java.util.ServiceLoader}.
   *
   * @return the discovered server, or empty when none is available
   */
  static Optional<WebSocketServer> find() {
    return find(BeanPool.instance());
  }

  /**
   * Finds the active {@link WebSocketServer} bean in {@code pool} or the first
   * implementation discovered via {@link java.util.ServiceLoader}.
   *
   * @param pool the bean pool to search
   * @return the discovered server, or empty when none is available
   */
  static Optional<WebSocketServer> find(final BeanPool pool) {
    final Optional<WebSocketServer> bean = pool == null ? Optional.empty() : pool.find(WebSocketServer.class);
    return bean.isPresent() ? bean : WebSocketServerLoader.SERVER;
  }

  /**
   * Reports whether a {@link WebSocketServer} implementation is available in
   * {@code pool} (without instantiating lazy factories) or via
   * {@link java.util.ServiceLoader}.
   *
   * @param pool the bean pool to inspect
   * @return {@code true} when a WebSocket server implementation is present
   */
  static boolean isPresent(final BeanPool pool) {
    return (pool != null && pool.findDefinition(WebSocketServer.class).isPresent())
        || WebSocketServerLoader.SERVER.isPresent();
  }

  /**
   * Loads the first {@link WebSocketServer} implementation available in
   * {@link BeanPool} or on the classpath via {@link java.util.ServiceLoader}.
   *
   * @return the discovered server implementation
   * @throws IllegalStateException if no implementation is available
   */
  static WebSocketServer load() {
    return find().orElseThrow(() -> new IllegalStateException("No WebSocketServer implementation on classpath"));
  }
}
