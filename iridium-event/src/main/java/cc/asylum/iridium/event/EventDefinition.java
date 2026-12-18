package cc.asylum.iridium.event;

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
   * Returns the handlers invoked for the event.
   *
   * @return the handlers
   */
  EventHandler<E>[] handlers();

  /**
   * Dispatches the event to every handler in order.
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
   * Creates an {@link EventDefinition} backed by the given id, event type and
   * handlers.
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
