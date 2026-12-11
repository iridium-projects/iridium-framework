package cc.asylum.iridium.web.webserver;

import cc.asylum.iridium.core.annotation.Internal;
import cc.asylum.iridium.web.router.Router;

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
