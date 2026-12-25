package io.iridium4j.ws.handler;

import io.iridium4j.session.WebSocketSession;

@FunctionalInterface
/**
 * Handles a decoded WebSocket message that produces no reply.
 */
public interface WebSocketVoidMessageHandler {

  /**
   * Handles a decoded and validated message that produces no reply.
   *
   * @param session the sending session
   * @param message the decoded message
   * @throws Exception if handling fails
   */
  void handle(final WebSocketSession session, final Object message) throws Exception;
}
