package cc.asylum.iridium.event;

public interface EventDefinition<E> {

  int id();

  Class<E> type();

  EventHandler<E>[] handlers();

  default void dispatch(final E event) {
    final EventHandler<E>[] handlers = handlers();
    for (int i = 0; i < handlers.length; i++) {
      handlers[i].run(event);
    }
  }
}
