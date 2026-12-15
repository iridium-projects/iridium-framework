package cc.asylum.iridium.ws;

import cc.asylum.iridium.ws.handler.WebSocketMessageHandler;

/**
 * Associates a decoded message type with its handler and optional destination.
 *
 * @param type the message type handled by this route
 * @param sendTo the destination for replies, or {@code null} to reply on the
 *     current connection
 * @param handler the handler that processes the message
 */
public record WebSocketMessageRoute(
    Class<?> type,
    String sendTo,
    WebSocketMessageHandler handler) {
}
