package io.iridium4j.ws.handler;

import io.iridium4j.session.WebSocketSession;

/**
 * Handles a WebSocket connection closing.
 */
@FunctionalInterface
public interface WebSocketCloseHandler {

  /**
   * Handles a closing connection.
   *
   * @param session the closing session
   * @param status the close status code
   * @param reason the close reason
   * @throws Exception if handling fails
   */
  void close(final WebSocketSession session, final int status, final String reason) throws Exception;
}
