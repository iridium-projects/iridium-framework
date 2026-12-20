package cc.asylum.iridium.web.middleware;

import cc.asylum.iridium.web.router.Request;
import cc.asylum.iridium.web.response.Response;

/**
 * Intercepts requests before they reach the route handler.
 */
@FunctionalInterface
public interface Middleware {

  /**
   * Handles the request, optionally delegating to {@code next}.
   *
   * @param request the current request
   * @param next the continuation for the remaining chain
   * @return the response
   * @throws Exception if handling fails
   */
  Response<?> handle(final Request request, final Next next) throws Exception;

  /**
   * Ordering priority; lower values run first.
   *
   * @return the priority, {@code 0} by default
   */
  default int priority() {
    return 0;
  }

  /**
   * Indicates whether this middleware may block and every request must be
   * dispatched away from the web server's IO thread.
   *
   * @return {@code true} if the middleware is blocking, {@code false} by default
   */
  default boolean blocking() {
    return false;
  }

  /**
   * Continuation that invokes the next middleware or terminal handler.
   */
  interface Next {
    /**
     * Proceeds to the next element of the chain.
     *
     * @return the response
     * @throws Exception if handling fails
     */
    Response<?> proceed() throws Exception;
  }
}
