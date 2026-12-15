package cc.asylum.iridium.data.repository.paging;

import lombok.NonNull;

import java.util.ArrayList;
import java.util.List;

/**
 * Immutable sort specification consisting of an ordered list of property
 * {@link Order} directives.
 *
 * @param orders the sort orders, in priority order
 */
public record Sort(@NonNull List<Order> orders) {

  private static final Sort UNSORTED = new Sort(List.of());

  /**
   * Defensively copies the sort orders.
   *
   * @param orders the sort orders
   */
  public Sort {
    orders = List.copyOf(orders);
  }

  /**
   * Returns an empty, unsorted {@link Sort}.
   *
   * @return an unsorted instance
   */
  public static Sort unsorted() {
    return UNSORTED;
  }

  /**
   * Creates a {@link Sort} from the given order directives.
   *
   * @param orders the sort orders
   * @return a new sort
   */
  public static Sort by(final @NonNull Order... orders) {
    return orders.length == 0 ? UNSORTED : new Sort(List.of(orders));
  }

  /**
   * Creates a single-property ascending sort.
   *
   * @param property the entity property path
   * @return an ascending sort
   */
  public static Sort asc(final @NonNull String property) {
    return by(Order.asc(property));
  }

  /**
   * Creates a single-property descending sort.
   *
   * @param property the entity property path
   * @return a descending sort
   */
  public static Sort desc(final @NonNull String property) {
    return by(Order.desc(property));
  }

  /**
   * Combines this sort with another, appending {@code other}'s orders after this one's.
   *
   * @param other the sort to append
   * @return the combined sort
   */
  public Sort and(final @NonNull Sort other) {
    if (other.orders.isEmpty()) {
      return this;
    }
    if (orders.isEmpty()) {
      return other;
    }
    final List<Order> combined = new ArrayList<>(orders.size() + other.orders.size());
    combined.addAll(orders);
    combined.addAll(other.orders);
    return new Sort(combined);
  }

  /**
   * Returns whether at least one sort order is defined.
   *
   * @return {@code true} when sorted
   */
  public boolean isSorted() {
    return !orders.isEmpty();
  }

  /**
   * Sort direction for a single property.
   */
  public enum Direction {

    /** Ascending order. */
    ASC,

    /** Descending order. */
    DESC
  }

  /**
   * A single property sort directive.
   *
   * @param property  the entity property path
   * @param direction the sort direction
   */
  public record Order(@NonNull String property, @NonNull Direction direction) {

    /**
     * Validates that {@code property} is not blank.
     *
     * @param property  the entity property path
     * @param direction the sort direction
     */
    public Order {
      if (property.isBlank()) {
        throw new IllegalArgumentException("property must not be blank");
      }
    }

    /**
     * Creates an ascending order for the given property.
     *
     * @param property the entity property path
     * @return an ascending order
     */
    public static Order asc(final @NonNull String property) {
      return new Order(property, Direction.ASC);
    }

    /**
     * Creates a descending order for the given property.
     *
     * @param property the entity property path
     * @return a descending order
     */
    public static Order desc(final @NonNull String property) {
      return new Order(property, Direction.DESC);
    }
  }
}
