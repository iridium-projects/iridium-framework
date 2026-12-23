package cc.asylum.iridium;

import cc.asylum.iridium.core.util.ServiceUtils;

/**
 * Lazily resolves the single {@link WebSocket} client implementation available
 * through {@link java.util.ServiceLoader}. Internal to the WebSocket runtime.
 */
final class WebSocketLoader {

  static final WebSocket CLIENT = ServiceUtils.loadRequired(WebSocket.class);

  private WebSocketLoader() {
  }
}
