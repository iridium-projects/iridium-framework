package cc.asylum.iridium.web.router;

import cc.asylum.iridium.web.response.Response;

/**
 * Handles a matched request and produces a response.
 */
@FunctionalInterface
public interface Handler {

  /**
   * Handles the request.
   *
   * @param request the current request
   * @return the response
   * @throws Exception if handling fails
   */
  Response<?> handle(final Request request) throws Exception;

  /**
   * Indicates whether the handler consumes the request body, allowing the
   * router to read it before invoking the handler.
   *
   * @return {@code true} if the body should be read, {@code false} by default
   */
  default boolean readsBody() {
    return false;
  }
}
