package cc.asylum.iridium.event;

import cc.asylum.iridium.event.worker.EventDelivery;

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

  private static int slots(final int capacity) {
    if (capacity < 2 || Integer.bitCount(capacity) != 1) {
      throw new IllegalArgumentException("queueSlots must be a power of two");
    }

    return capacity;
  }
}
