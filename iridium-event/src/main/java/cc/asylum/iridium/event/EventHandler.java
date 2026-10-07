package cc.asylum.iridium.event;

@FunctionalInterface
public interface EventHandler<E> {

  void run(final E e);

}
