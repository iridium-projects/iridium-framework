package io.iridium4j.ws.test;

/**
 * Selects how the embedded WebSocket server is configured for a test context.
 */
public enum WebSocketEnvironment {

  /**
   * Starts the real {@link io.iridium4j.ws.server.WebSocketServer} bound to
   * {@code 127.0.0.1} on an OS-assigned ephemeral port ({@code 0}) and exposes
   * a {@link WebSocketTestClient} wired to {@link io.iridium4j.config.WebSocketConfig}.
   */
  RANDOM_PORT,

  /**
   * Skips starting {@link io.iridium4j.ws.server.WebSocketServerLifecycle} and
   * registers no WebSocket test client.
   */
  NONE
}
