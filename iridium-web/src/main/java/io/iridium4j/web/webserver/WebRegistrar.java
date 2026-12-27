package io.iridium4j.web.webserver;

import io.iridium4j.core.annotation.Internal;
import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.web.router.Router;

/**
 * Service-provider hook for populating a {@link Router} with generated routes
 * resolved against a specific {@link BeanPool}.
 */
@Internal
public interface WebRegistrar {

  /**
   * Registers routes and middleware on the given router using beans resolved
   * from {@code pool}.
   *
   * @param router the router to populate
   * @param pool   the bean pool supplying controllers and middleware dependencies
   */
  void register(final Router router, final BeanPool pool);

  /**
   * Registers routes and middleware on the given router using the process-wide
   * {@link BeanPool#instance()}.
   *
   * @param router the router to populate
   */
  default void register(final Router router) {
    this.register(router, BeanPool.instance());
  }
}
