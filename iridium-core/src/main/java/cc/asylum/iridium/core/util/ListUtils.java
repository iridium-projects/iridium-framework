package cc.asylum.iridium.core.util;

import cc.asylum.iridium.core.annotation.Internal;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Helpers for safely inspecting and ordering collections.
 */
@Internal
public final class ListUtils {

  private ListUtils() {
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

  /**
   * Tests whether a collection is {@code null} or empty.
   *
   * @param values the collection to inspect, may be {@code null}
   * @return {@code true} when {@code null} or empty
   */
  public static boolean isEmpty(final Collection<?> values) {
    return values == null || values.isEmpty();
  }

  /**
   * Orders items using identity-based dependency tracking so dependencies appear
   * before dependents.
   *
   * <p>If a cycle prevents further progress, remaining unplaced items are
   * appended in their original encounter order.
   *
   * @param items the items to sort, may be {@code null}
   * @param dependencies map from each item to the dependencies that must precede it, may be {@code null}
   * @param <T> the item type
   * @return a new list in dependency order, or an empty list when {@code items} is null or empty
   */
  public static <T> List<T> topologicalSort(
      final Collection<T> items,
      final Map<T, ? extends Collection<T>> dependencies
  ) {
    if (isEmpty(items)) {
      return List.of();
    }

    final List<T> ordered = new ArrayList<>(items.size());
    final Set<T> placed = Collections.newSetFromMap(new IdentityHashMap<>());
    while (placed.size() < items.size()) {
      boolean progressed = false;
      for (final T item : items) {
        final Collection<T> deps = dependencies == null ? null : dependencies.get(item);
        if (placed.contains(item) || (deps != null && !placed.containsAll(deps))) {
          continue;
        }

        ordered.add(item);
        placed.add(item);
        progressed = true;
      }

      if (!progressed) {
        items.stream().filter(item -> !placed.contains(item)).forEach(ordered::add);
        break;
      }
    }
    return ordered;
  }
}
