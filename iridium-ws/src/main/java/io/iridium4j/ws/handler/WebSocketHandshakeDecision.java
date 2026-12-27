package io.iridium4j.ws.handler;

import java.util.Map;

/**
 * Outcome returned by a {@link WebSocketHandshakeInterceptor} or
 * {@link WebSocketHandler#beforeHandshake(io.iridium4j.session.WebSocketHandshake)}
 * before the HTTP connection is upgraded to a WebSocket.
 */
public sealed interface WebSocketHandshakeDecision
  permits WebSocketHandshakeDecision.Accept, WebSocketHandshakeDecision.Reject {

  /**
   * Accepts the WebSocket upgrade and optionally seeds attributes into the
   * opened {@link io.iridium4j.session.WebSocketSession#attributes()} map
   * before {@code @OnOpen} runs.
   *
   * @param attributes initial session attributes
   */
  record Accept(Map<String, Object> attributes) implements WebSocketHandshakeDecision {
    public Accept {
      attributes = attributes == null || attributes.isEmpty() ? Map.of() : Map.copyOf(attributes);
    }
  }

  /**
   * Rejects the WebSocket upgrade with an HTTP error status code before the
   * connection is upgraded.
   *
   * @param statusCode HTTP error status code in {@code 400..599}
   * @param message    short human-readable rejection reason
   */
  record Reject(int statusCode, String message) implements WebSocketHandshakeDecision {
    public Reject {
      if (statusCode < 400 || statusCode > 599) {
        throw new IllegalArgumentException(
          "WebSocket handshake rejection status code must be between 400 and 599, got " + statusCode
        );
      }
      message = message == null || message.isBlank() ? "Handshake rejected" : message;
    }
  }

  /**
   * Returns an acceptance decision with no initial session attributes.
   *
   * @return an {@link Accept} decision
   */
  static Accept accept() {
    return new Accept(Map.of());
  }

  /**
   * Returns an acceptance decision carrying initial session attributes.
   *
   * @param attributes initial session attributes
   * @return an {@link Accept} decision
   */
  static Accept accept(final Map<String, Object> attributes) {
    return new Accept(attributes);
  }

  /**
   * Returns a rejection decision with the given HTTP status code and message.
   *
   * @param statusCode HTTP error status code ({@code 400..599})
   * @param message    rejection reason
   * @return a {@link Reject} decision
   */
  static Reject reject(final int statusCode, final String message) {
    return new Reject(statusCode, message);
  }

  /**
   * Returns an HTTP {@code 401 Unauthorized} rejection decision.
   *
   * @param message rejection reason
   * @return a {@link Reject} decision with status {@code 401}
   */
  static Reject unauthorized(final String message) {
    return new Reject(401, message == null || message.isBlank() ? "Unauthorized" : message);
  }

  /**
   * Returns an HTTP {@code 403 Forbidden} rejection decision.
   *
   * @param message rejection reason
   * @return a {@link Reject} decision with status {@code 403}
   */
  static Reject forbidden(final String message) {
    return new Reject(403, message == null || message.isBlank() ? "Forbidden" : message);
  }
}
