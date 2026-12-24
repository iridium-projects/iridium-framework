package cc.asylum.iridium.ws.server;

import cc.asylum.iridium.core.util.ServiceUtils;

import java.util.Optional;

/**
 * Lazily resolves the single {@link WebSocketServer} implementation available
 * through {@link java.util.ServiceLoader}. Internal to the WebSocket server runtime.
 */
final class WebSocketServerLoader {

  static final Optional<WebSocketServer> SERVER = ServiceUtils.findFirst(WebSocketServer.class);

  private WebSocketServerLoader() {
  }
}
