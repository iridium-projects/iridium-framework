package io.iridium4j.session;

/**
 * Transport-level connection abstraction used by {@link WebSocketSession}.
 *
 * <p>Implementations adapt a concrete WebSocket library to the simple text-frame
 * operations required by the framework.
 */
public interface WebSocketConnection {

  /**
   * Returns the transport-level connection id.
   *
   * @return the unique connection id
   */
  String id();

  /**
   * Returns the path this connection was opened on.
   *
   * @return the request path
   */
  String path();

  /**
   * Returns the negotiated WebSocket subprotocol.
   *
   * @return the subprotocol, or {@code null} if none was negotiated
   */
  default String protocol() {
    return null;
  }

  /**
   * Returns the read-only HTTP upgrade handshake metadata for this connection.
   *
   * @return the handshake metadata
   */
  default WebSocketHandshake handshake() {
    return WebSocketHandshake.empty(this.path());
  }

  /**
   * Sends a text frame.
   *
   * @param text the frame text
   * @throws Exception if the frame cannot be sent
   */
  void sendText(final String text) throws Exception;

  /**
   * Closes the connection.
   *
   * @param status the close status code
   * @param reason the close reason
   * @throws Exception if the connection cannot be closed
   */
  void close(final int status, final String reason) throws Exception;
}
