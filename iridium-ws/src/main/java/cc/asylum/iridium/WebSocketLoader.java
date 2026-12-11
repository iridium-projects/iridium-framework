package cc.asylum.iridium;

import java.util.ServiceLoader;

/**
 * Lazily resolves the single {@link WebSocket} client implementation available
 * through {@link ServiceLoader}. Internal to the WebSocket runtime.
 */
final class WebSocketLoader {

  static final WebSocket CLIENT = ServiceLoader.load(WebSocket.class)
      .findFirst()
      .orElseThrow(() -> new IllegalStateException("No WebSocket implementation on classpath"));

  private WebSocketLoader() {
  }
}
