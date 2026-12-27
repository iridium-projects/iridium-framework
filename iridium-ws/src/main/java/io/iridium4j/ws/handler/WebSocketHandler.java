package io.iridium4j.ws.handler;

import io.iridium4j.session.WebSocketHandshake;
import io.iridium4j.session.WebSocketSession;

/**
 * Low-level transport callback for WebSocket connection lifecycle events.
 *
 * <p>Handlers receive raw frame text; decoding and dispatch are the
 * responsibility of the implementation, such as {@code WebSocketRouter}.
 */
public interface WebSocketHandler {

  /**
   * Evaluates whether an incoming HTTP upgrade request should be accepted or
   * rejected before establishing the WebSocket connection.
   *
   * @param handshake the read-only HTTP upgrade handshake metadata
   * @return the handshake decision, accepting by default
   */
  default WebSocketHandshakeDecision beforeHandshake(final WebSocketHandshake handshake) {
    return WebSocketHandshakeDecision.accept();
  }

  /**
   * Called when a connection opens.
   *
   * @param session the newly opened session
   */
  void onOpen(final WebSocketSession session);

  /**
   * Called when a raw frame arrives.
   *
   * @param session the sending session
   * @param text    the raw frame text
   */
  void onMessage(final WebSocketSession session, final String text);

  /**
   * Called when a connection closes.
   *
   * @param session the closing session
   * @param status  the close status code
   * @param reason  the close reason
   */
  void onClose(final WebSocketSession session, final int status, final String reason);

  /**
   * Called when a connection reports an error.
   *
   * @param session the affected session
   * @param error   the failure
   */
  void onError(final WebSocketSession session, final Throwable error);
}
