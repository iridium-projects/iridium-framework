package cc.asylum.iridium.ws.server;

import java.util.ServiceLoader;

/**
 * Lazily resolves the single {@link WebSocketServer} implementation available
 * through {@link ServiceLoader}. Internal to the WebSocket server runtime.
 */
final class WebSocketServerLoader {

  static final WebSocketServer SERVER = ServiceLoader.load(WebSocketServer.class)
      .findFirst()
      .orElseThrow(() -> new IllegalStateException("No WebSocketServer implementation on classpath"));

  private WebSocketServerLoader() {
  }
}
