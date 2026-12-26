package io.iridium4j.web.middleware;

import io.iridium4j.core.annotation.Internal;
import lombok.NonNull;

/**
 * Pairs a registered {@link MiddlewareHandler} with its ordering priority.
 *
 * @param handler  the middleware handler
 * @param priority ordering priority; lower values run first
 */
@Internal
public record MiddlewareEntry(MiddlewareHandler handler, int priority) implements Comparable<MiddlewareEntry> {

  @Override
  public int compareTo(final @NonNull MiddlewareEntry other) {
    return Integer.compare(this.priority, other.priority());
  }
}
