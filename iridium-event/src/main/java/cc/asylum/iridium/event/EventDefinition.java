package cc.asylum.iridium.event;

import java.util.Arrays;
import java.util.Comparator;

/**
 * Defines the handlers invoked for an event type.
 *
 * @param <E> the event type
 */
public interface EventDefinition<E> {

  /**
   * Returns the numeric id of the definition.
   *
   * @return the definition id
   */
  int id();

  /**
   * Returns the event type.
   *
   * @return the event class
   */
  Class<E> type();

  /**
   * Returns the handlers invoked for the event, sorted by ascending
   * {@link EventHandler#priority()}.
   *
   * @return the handlers
   */
  EventHandler<E>[] handlers();

  /**
   * Dispatches the event to every handler in priority order.
   *
   * @param event the event to dispatch
   */
  default void dispatch(final E event) {
    final EventHandler<E>[] handlers = handlers();

    for (final EventHandler<E> handler : handlers) {
      handler.run(event);
    }
  }

  /**
   * Merges this definition's handlers with another definition for the same
   * event type, sorting all handlers by ascending priority.
   *
   * @param other the other definition to merge
   * @return a merged definition containing all handlers
   */
  @SuppressWarnings("unchecked")
  default EventDefinition<E> merge(final EventDefinition<E> other) {
    final EventHandler<E>[] left = handlers();
    final EventHandler<E>[] right = other.handlers();
    final EventHandler<E>[] combined = Arrays.copyOf(left, left.length + right.length);
    System.arraycopy(right, 0, combined, left.length, right.length);
    return of(id(), type(), combined);
  }

  /**
   * Creates an {@link EventDefinition} backed by the given id, event type and
   * handlers, sorted by ascending {@link EventHandler#priority()}.
   *
   * @param id the numeric definition id
   * @param type the event class
   * @param handlers the handlers invoked for the event
   * @param <E> the event type
   * @return a new event definition
   */
  @SafeVarargs
  static <E> EventDefinition<E> of(final int id, final Class<E> type, final EventHandler<E>... handlers) {
    final EventHandler<E>[] copy = handlers.clone();
    Arrays.sort(copy, Comparator.comparingInt(EventHandler::priority));
    return new EventDefinition<>() {
      @Override
      public int id() {
        return id;
      }

      @Override
      public Class<E> type() {
        return type;
      }

      @Override
      public EventHandler<E>[] handlers() {
        return copy;
      }
    };
  }
}
