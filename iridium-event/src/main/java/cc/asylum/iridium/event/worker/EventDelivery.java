package cc.asylum.iridium.event.worker;

import cc.asylum.iridium.event.EventDefinition;

/**
 * Holds an event pulled from a lane until a worker dispatches it.
 *
 * @param <E> the event type
 */
public final class EventDelivery<E> {

  private EventDefinition<E> definition;
  private E event;

  /**
   * Stores the published definition and payload for dispatch.
   *
   * @param published the event definition
   * @param payload the event payload
   */
  @SuppressWarnings("unchecked")
  public void take(final EventDefinition<?> published, final Object payload) {
    definition = (EventDefinition<E>) published;
    event = (E) payload;
  }

  /**
   * Returns whether a delivery is waiting to be dispatched.
   *
   * @return {@code true} when an event is pending
   */
  public boolean pending() {
    return definition != null;
  }

  /**
   * Dispatches the stored event and clears the delivery.
   */
  public void dispatch() {
    final EventDefinition<E> published = definition;
    final E payload = event;
    definition = null;
    event = null;
    published.dispatch(payload);
  }
}
