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

  /**
   * Execution priority for this handler. Lower values run first.
   *
   * @return the handler priority, defaulting to {@code 0}
   */
  default int priority() {
    return 0;
  }

  /**
   * Wraps a handler with an explicit execution priority.
   *
   * @param priority the execution priority (lower runs first)
   * @param handler the delegate handler
   * @param <E> the event type
   * @return a prioritized handler
   */
  static <E> EventHandler<E> of(final int priority, final EventHandler<E> handler) {
    return new EventHandler<>() {
      @Override
      public void run(final E e) {
        handler.run(e);
      }

      @Override
      public int priority() {
        return priority;
      }
    };
  }
}
