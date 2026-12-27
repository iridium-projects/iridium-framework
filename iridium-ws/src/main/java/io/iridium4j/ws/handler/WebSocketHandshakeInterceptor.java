package io.iridium4j.ws.handler;

import io.iridium4j.session.WebSocketHandshake;

/**
 * Interceptor evaluated before an incoming HTTP upgrade request is accepted
 * as a WebSocket connection.
 *
 * <p>Implementations registered as managed beans (e.g. {@code @Component}) are
 * automatically discovered by {@link io.iridium4j.ws.WebSocketRouter}.
 */
@FunctionalInterface
public interface WebSocketHandshakeInterceptor {

  /**
   * Inspects the HTTP upgrade handshake and decides whether to accept (with
   * optional session attributes) or reject it before upgrade.
   *
   * @param handshake the read-only HTTP upgrade handshake metadata
   * @return the accept or reject decision
   */
  WebSocketHandshakeDecision beforeHandshake(final WebSocketHandshake handshake);
}
