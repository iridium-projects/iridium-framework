package cc.asylum.iridium.core.util;

import cc.asylum.iridium.core.annotation.Internal;

import java.util.Collection;
import java.util.List;

/**
 * Helpers for safely inspecting collections.
 */
@Internal
public final class Lists {

  private Lists() {
  }

  /**
   * Returns the first element of the list.
   *
   * @param values the list to inspect, may be {@code null}
   * @param <T> the element type
   * @return the first element, or {@code null} when the list is null or empty
   */
  public static <T> T first(final List<T> values) {
    return values == null || values.isEmpty() ? null : values.get(0);
  }

  /**
   * Returns the first element of the collection.
   *
   * <p>For collections with a defined iteration order, the first encountered
   * element is returned.
   *
   * @param values the collection to inspect, may be {@code null}
   * @param <T> the element type
   * @return the first element, or {@code null} when the collection is null or empty
   */
  public static <T> T first(final Collection<T> values) {
    return values == null || values.isEmpty() ? null : values.iterator().next();
  }
}
