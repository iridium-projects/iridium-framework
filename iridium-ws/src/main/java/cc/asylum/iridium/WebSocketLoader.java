package cc.asylum.iridium;

import cc.asylum.iridium.core.util.ServiceUtils;

import java.util.Optional;

/**
 * Lazily resolves the single {@link WebSocket} client implementation available
 * through {@link java.util.ServiceLoader}. Internal to the WebSocket runtime.
 */
final class WebSocketLoader {

  static final Optional<WebSocket> CLIENT = ServiceUtils.findFirst(WebSocket.class);

  private WebSocketLoader() {
  }
}
