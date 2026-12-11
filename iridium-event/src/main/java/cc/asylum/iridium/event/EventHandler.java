package cc.asylum.iridium.event;

/**
 * Handles an event of type {@code E}.
 *
 * @param <E> the event type
 */
@FunctionalInterface
public interface EventHandler<E> {

  /**
   * Handles the event.
   *
   * @param e the event instance
   */
  void run(final E e);

}
