package io.iridium4j.web.webserver;

import io.iridium4j.core.annotation.Internal;
import io.iridium4j.web.router.Router;

/**
 * Service-provider hook for populating a {@link Router} with generated routes.
 */
@Internal
public interface WebRegistrar {

  /**
   * Registers routes and middleware on the given router.
   *
   * @param router the router to populate
   */
  void register(final Router router);
}
