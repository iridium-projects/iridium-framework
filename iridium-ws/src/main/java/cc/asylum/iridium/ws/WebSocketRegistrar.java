package cc.asylum.iridium.ws;

import cc.asylum.iridium.core.annotation.Internal;

@Internal
/**
 * Service-provider hook that registers WebSocket endpoints with a router.
 *
 * <p>Implementations are discovered with {@link java.util.ServiceLoader} when
 * the router is loaded.
 */
public interface WebSocketRegistrar {

  /**
   * Registers endpoints with the router.
   *
   * @param router the router to populate
   */
  void register(WebSocketRouter router);
}
