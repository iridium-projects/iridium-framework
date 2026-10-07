package cc.asylum.iridium.event;

public interface EventDefinition<E> {

  int id();

  Class<E> type();

  EventHandler<E>[] handlers();

  default void dispatch(final E event) {
    final EventHandler<E>[] handlers = handlers();

    for (final EventHandler<E> handler : handlers) {
      handler.run(event);
    }
  }
}
