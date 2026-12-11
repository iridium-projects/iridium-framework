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
}
