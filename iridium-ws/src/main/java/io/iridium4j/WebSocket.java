package io.iridium4j;

import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.session.WebSocketSession;

import java.util.Optional;

/**
 * The pluggable client side of iridium-ws. A transport implements this to open
 * a connection to a server, including the handshake and subprotocol selection.
 */
public interface WebSocket {

  /**
   * Opens a connection to the given URL, performing the handshake.
   *
   * @param url the server URL; may be {@code null} for transport-specific
   *     defaults
   * @return the established session
   * @throws Exception if the connection or handshake fails
   */
  WebSocketSession connect(String url) throws Exception;

  /**
   * Opens a connection using the transport's default URL.
   *
   * @return the established session
   * @throws Exception if the connection or handshake fails
   */
  default WebSocketSession connect() throws Exception {
    return connect(null);
  }

  /**
   * Finds the active {@link WebSocket} client in {@link BeanPool#instance()} or
   * the first implementation discovered via {@link java.util.ServiceLoader}.
   *
   * @return the discovered client, or empty when none is available
   */
  static Optional<WebSocket> find() {
    return find(BeanPool.instance());
  }

  /**
   * Finds the active {@link WebSocket} client in {@code pool} or the first
   * implementation discovered via {@link java.util.ServiceLoader}.
   *
   * @param pool the bean pool to search
   * @return the discovered client, or empty when none is available
   */
  static Optional<WebSocket> find(final BeanPool pool) {
    final Optional<WebSocket> bean = pool == null ? Optional.empty() : pool.find(WebSocket.class);
    return bean.isPresent() ? bean : WebSocketLoader.CLIENT;
  }

  /**
   * Loads the first {@link WebSocket} implementation available in
   * {@link BeanPool#instance()} or on the classpath via
   * {@link java.util.ServiceLoader}.
   *
   * @return the discovered client implementation
   * @throws IllegalStateException if no implementation is available
   */
  static WebSocket load() {
    return load(BeanPool.instance());
  }

  /**
   * Loads the first {@link WebSocket} implementation available in {@code pool}
   * or on the classpath via {@link java.util.ServiceLoader}.
   *
   * @param pool the bean pool to search
   * @return the discovered client implementation
   * @throws IllegalStateException if no implementation is available
   */
  static WebSocket load(final BeanPool pool) {
    return find(pool).orElseThrow(() -> new IllegalStateException("No WebSocket implementation on classpath"));
  }
}
