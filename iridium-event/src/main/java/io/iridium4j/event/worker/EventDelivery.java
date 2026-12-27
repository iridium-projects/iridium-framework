package io.iridium4j.event.worker;

import io.iridium4j.event.EventDefinition;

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
   * Returns the pending event payload, or {@code null} when no event is queued.
   *
   * @return the pending event payload
   */
  public E event() {
    return event;
  }

  /**
   * Dispatches the stored event and clears the delivery, returning the
   * dispatched payload.
   *
   * @return the dispatched event payload
   */
  public E dispatch() {
    final EventDefinition<E> published = definition;
    final E payload = event;
    definition = null;
    event = null;
    published.dispatch(payload);
    return payload;
  }
}
