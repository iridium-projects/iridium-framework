package io.iridium4j.web.processor.route;

import io.iridium4j.core.annotation.Internal;

/**
 * Compile-time service-provider hook allowing framework modules (such as
 * {@code iridium-security}) to contribute fields, constructor initialization,
 * pre-invocation guard statements, and post-invocation response transforms to
 * generated {@link io.iridium4j.web.router.Handler} classes.
 */
@Internal
public interface RouteHandlerContributor {

  /**
   * Contributes generated handler code for a controller method.
   *
   * @param context the compile-time handler generation context
   * @return {@code true} to continue generation, or {@code false} if a
   *         compile-time diagnostic was reported and route generation should
   *         abort
   */
  boolean contribute(final RouteHandlerContext context);
}
