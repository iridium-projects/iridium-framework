package io.iridium4j.ws.handler;

import io.iridium4j.session.WebSocketSession;

/**
 * Handles a decoded WebSocket message and optionally produces a reply.
 */
@FunctionalInterface
public interface WebSocketMessageHandler {

  /**
   * Handles a decoded and validated message.
   *
   * @param session the sending session
   * @param message the decoded message
   * @return the reply to send, or {@code null} for no reply
   * @throws Exception if handling fails
   */
  Object handle(final WebSocketSession session, final Object message) throws Exception;
}
