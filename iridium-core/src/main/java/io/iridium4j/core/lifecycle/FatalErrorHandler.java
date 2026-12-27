package io.iridium4j.core.lifecycle;

import io.iridium4j.core.annotation.Internal;

/**
 * Callback hook invoked when an unrecoverable fatal error occurs on a
 * framework worker or lifecycle thread.
 */
@Internal
@FunctionalInterface
public interface FatalErrorHandler {

  /**
   * Handles an unrecoverable fatal error.
   *
   * @param error the fatal error
   */
  void onFatalError(final Throwable error);
}
