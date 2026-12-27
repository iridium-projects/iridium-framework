package io.iridium4j.ws;

import io.iridium4j.core.annotation.Internal;
import io.iridium4j.core.bean.BeanPool;

/**
 * Service-provider hook that registers WebSocket endpoints with a router using
 * controllers resolved from a specific {@link BeanPool}.
 *
 * <p>Implementations are discovered with {@link java.util.ServiceLoader} when
 * the router is loaded.
 */
@Internal
public interface WebSocketRegistrar {

  /**
   * Registers endpoints with the router using beans resolved from {@code pool}.
   *
   * @param router the router to populate
   * @param pool   the bean pool supplying WebSocket controller instances
   */
  void register(final WebSocketRouter router, final BeanPool pool);

  /**
   * Registers endpoints with the router using the process-wide
   * {@link BeanPool#instance()}.
   *
   * @param router the router to populate
   */
  default void register(final WebSocketRouter router) {
    this.register(router, BeanPool.instance());
  }
}
