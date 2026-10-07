package cc.asylum.iridium.event.worker;

import cc.asylum.iridium.event.EventDefinition;

public final class EventDelivery<E> {

  private EventDefinition<E> definition;
  private E event;

  @SuppressWarnings("unchecked")
  public void take(final EventDefinition<?> published, final Object payload) {
    definition = (EventDefinition<E>) published;
    event = (E) payload;
  }

  public boolean pending() {
    return definition != null;
  }

  public void dispatch() {
    final EventDefinition<E> published = definition;
    final E payload = event;
    definition = null;
    event = null;
    published.dispatch(payload);
  }
}
