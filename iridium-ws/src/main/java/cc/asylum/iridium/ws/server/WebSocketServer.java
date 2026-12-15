package cc.asylum.iridium.ws.server;

import cc.asylum.iridium.ws.WebSocketRouter;
import cc.asylum.iridium.ws.handler.WebSocketHandler;

/**
 * Pluggable WebSocket server transport.
 *
 * <p>Implementations are discovered with {@link java.util.ServiceLoader} and
 * delegate connection lifecycle events to a {@link WebSocketHandler}.
 */
public interface WebSocketServer {

  /**
   * Starts the server and dispatches connection events to a handler.
   *
   * @param port the TCP port to listen on
   * @param host the bind host, or {@code null} for all interfaces
   * @param handler the lifecycle handler
   */
  void start(int port, String host, WebSocketHandler handler);

  /**
   * Starts the server with a router loaded from the classpath.
   *
   * @param port the TCP port to listen on
   * @param host the bind host, or {@code null} for all interfaces
   */
  default void start(final int port, final String host) {
    start(port, host, WebSocketRouter.load());
  }

  /**
   * Stops the server and releases its listening resources.
   */
  void stop();

  /**
   * Loads the first {@link WebSocketServer} implementation available on the
   * classpath via {@link java.util.ServiceLoader}.
   *
   * @return the discovered server implementation
   * @throws IllegalStateException if no implementation is available
   */
  static WebSocketServer load() {
    return WebSocketServerLoader.SERVER;
  }
}
