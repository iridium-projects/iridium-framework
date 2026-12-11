package cc.asylum.iridium.ws.handler;

import cc.asylum.iridium.session.WebSocketSession;

@FunctionalInterface
/**
 * Handles a WebSocket connection opening.
 */
public interface WebSocketOpenHandler {

  /**
   * Handles a newly opened connection.
   *
   * @param session the newly opened session
   * @throws Exception if handling fails
   */
  void open(final WebSocketSession session) throws Exception;
}
