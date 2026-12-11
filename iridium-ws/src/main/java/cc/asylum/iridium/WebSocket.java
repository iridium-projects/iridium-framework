package cc.asylum.iridium;

import cc.asylum.iridium.session.WebSocketSession;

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
   * Loads the first {@link WebSocket} implementation available on the
   * classpath via {@link java.util.ServiceLoader}.
   *
   * @return the discovered client implementation
   * @throws IllegalStateException if no implementation is available
   */
  static WebSocket load() {
    return WebSocketLoader.CLIENT;
  }
}
