package io.iridium4j.web.middleware;

import io.iridium4j.core.annotation.Internal;
import io.iridium4j.web.router.Handler;
import io.iridium4j.web.router.Request;
import io.iridium4j.web.response.Response;

import java.util.List;

/**
 * Wraps a terminal handler with an ordered list of middleware.
 */
@Internal
public final class MiddlewareChain {

  private final List<MiddlewareHandler> middlewareHandlers;
  private final Handler terminal;

  /**
   * Creates a chain around the given terminal handler.
   *
   * @param middlewareHandlers the middleware to apply, in execution order
   * @param terminal           the final handler
   */
  public MiddlewareChain(final List<MiddlewareHandler> middlewareHandlers, final Handler terminal) {
    this.middlewareHandlers = List.copyOf(middlewareHandlers);
    this.terminal = terminal;
  }

  /**
   * Runs the request through the chain.
   *
   * @param request the current request
   * @return the response from the terminal handler
   * @throws Exception if any middleware or the handler fails
   */
  public Response<?> invoke(final Request request) throws Exception {
    return this.next(0, request).proceed();
  }

  private MiddlewareHandler.Next next(final int index, final Request request) {
    if (index == middlewareHandlers.size()) {
      return () -> terminal.handle(request);
    }

    final MiddlewareHandler middlewareHandler = middlewareHandlers.get(index);
    return () -> middlewareHandler.handle(request, next(index + 1, request));
  }
}
