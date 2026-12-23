package cc.asylum.iridium.ws.server;

import cc.asylum.iridium.core.util.ServiceUtils;

/**
 * Lazily resolves the single {@link WebSocketServer} implementation available
 * through {@link java.util.ServiceLoader}. Internal to the WebSocket server runtime.
 */
final class WebSocketServerLoader {

  static final WebSocketServer SERVER = ServiceUtils.loadRequired(WebSocketServer.class);

  private WebSocketServerLoader() {
  }
}
