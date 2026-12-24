package cc.asylum.iridium;

import cc.asylum.iridium.core.bean.BeanPool;
import cc.asylum.iridium.session.WebSocketSession;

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
   * Finds the active {@link WebSocket} client in {@link BeanPool} or the first
   * implementation discovered via {@link java.util.ServiceLoader}.
   *
   * @return the discovered client, or empty when none is available
   */
  static Optional<WebSocket> find() {
    final Optional<WebSocket> bean = BeanPool.instance().find(WebSocket.class);
    return bean.isPresent() ? bean : WebSocketLoader.CLIENT;
  }

  /**
   * Loads the first {@link WebSocket} implementation available in
   * {@link BeanPool} or on the classpath via {@link java.util.ServiceLoader}.
   *
   * @return the discovered client implementation
   * @throws IllegalStateException if no implementation is available
   */
  static WebSocket load() {
    return find().orElseThrow(() -> new IllegalStateException("No WebSocket implementation on classpath"));
  }
}
