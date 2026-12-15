package cc.asylum.iridium.ws.handler;

import cc.asylum.iridium.session.WebSocketSession;

@FunctionalInterface
/**
 * Handles an error reported on a WebSocket connection.
 */
public interface WebSocketErrorHandler {

  /**
   * Handles an error on a connection.
   *
   * @param session the affected session
   * @param error the failure
   * @throws Exception if handling fails
   */
  void error(final WebSocketSession session, final Throwable error) throws Exception;
}
