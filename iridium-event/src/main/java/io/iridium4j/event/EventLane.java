package io.iridium4j.event;

import io.iridium4j.event.worker.EventDelivery;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;

/**
 * A fixed-capacity, single-producer/single-consumer ring buffer of published
 * events. Producers {@link #offer offer} definitions and payloads, consumers
 * {@link #poll poll} them into an {@link EventDelivery}. Internal to the event
 * worker.
 */
final class EventLane {

  private static final VarHandle SEQUENCE = MethodHandles.arrayElementVarHandle(long[].class);
  private static final VarHandle DEFINITION = MethodHandles.arrayElementVarHandle(EventDefinition[].class);
  private static final VarHandle EVENT = MethodHandles.arrayElementVarHandle(Object[].class);

  private final long[] sequence;
  private final EventDefinition<?>[] definition;
  private final Object[] event;
  private final int mask;
  private long published;
  private long consumed;

  /**
   * Creates a ring buffer lane with the given power-of-two capacity.
   *
   * @param capacity the number of ring buffer slots; must be a power of two
   *                 and at least {@code 2}
   * @throws IllegalArgumentException if {@code capacity} is not a power of two
   *                                  or is less than {@code 2}
   */
  EventLane(final int capacity) {
    final int slots = slots(capacity);
    sequence = new long[slots];
    definition = new EventDefinition<?>[slots];
    event = new Object[slots];
    mask = slots - 1;
    for (int i = 0; i < slots; i++) {
      sequence[i] = i;
    }
  }

  /**
   * Offers an event definition and payload into the next available slot.
   *
   * @param publishedDefinition the event definition describing how to dispatch
   * @param payload             the event payload
   * @return {@code true} if the event was enqueued, or {@code false} when full
   */
  boolean offer(final EventDefinition<?> publishedDefinition, final Object payload) {
    final long cursor = published;
    final int index = (int) cursor & mask;
    if ((long) SEQUENCE.getAcquire(sequence, index) != cursor) {
      return false;
    }

    DEFINITION.setRelease(definition, index, publishedDefinition);
    EVENT.setRelease(event, index, payload);
    SEQUENCE.setRelease(sequence, index, cursor + 1);
    published = cursor + 1;
    return true;
  }

  /**
   * Polls the next queued event into {@code delivery} if one is available.
   *
   * @param delivery the delivery container populated with the polled event
   * @return {@code true} if an event was polled, or {@code false} when empty
   */
  boolean poll(final EventDelivery<?> delivery) {
    final long cursor = consumed;
    final int index = (int) cursor & mask;
    if ((long) SEQUENCE.getAcquire(sequence, index) != cursor + 1) {
      return false;
    }

    delivery.take((EventDefinition<?>) DEFINITION.getAcquire(definition, index), EVENT.getAcquire(event, index));
    DEFINITION.setRelease(definition, index, null);
    EVENT.setRelease(event, index, null);
    SEQUENCE.setRelease(sequence, index, cursor + mask + 1);
    consumed = cursor + 1;
    return true;
  }

  /**
   * Reports whether no event is currently ready to be polled from this lane.
   *
   * @return {@code true} when the lane has no ready event
   */
  boolean isEmpty() {
    final long cursor = consumed;
    final int index = (int) cursor & mask;
    return (long) SEQUENCE.getAcquire(sequence, index) != cursor + 1;
  }

  private static int slots(final int capacity) {
    if (capacity < 2 || Integer.bitCount(capacity) != 1) {
      throw new IllegalArgumentException("queueSlots must be a power of two");
    }

    return capacity;
  }
}
