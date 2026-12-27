package io.iridium4j.event.test;

import io.iridium4j.core.context.TestResettable;
import io.iridium4j.event.EventBus;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Records events dispatched through an {@link EventBus} and provides blocking,
 * poll-free wait and assertion methods for tests.
 */
public final class EventRecorder implements TestResettable, AutoCloseable {

  private final List<Object> recorded = new CopyOnWriteArrayList<>();
  private final ReentrantLock lock = new ReentrantLock();
  private final Condition arrived = this.lock.newCondition();
  private final Consumer<Object> listener = this::record;
  private EventBus attachedBus;

  /**
   * Attaches this recorder to the given {@link EventBus}.
   *
   * @param bus the event bus to observe
   */
  public void attach(final EventBus bus) {
    Objects.requireNonNull(bus, "bus must not be null");
    this.detach();
    this.attachedBus = bus;
    bus.addListener(this.listener);
  }

  /**
   * Detaches this recorder from its attached {@link EventBus}, if any.
   */
  public void detach() {
    final EventBus bus = this.attachedBus;
    this.attachedBus = null;
    if (bus != null) {
      bus.removeListener(this.listener);
    }
  }

  @Override
  public void resetForNextTest() {
    this.clear();
  }

  @Override
  public void close() {
    this.detach();
  }

  /**
   * Records an event directly.
   *
   * @param event the observed event
   */
  public void record(final Object event) {
    if (event == null) {
      return;
    }

    this.lock.lock();
    try {
      this.recorded.add(event);
      this.arrived.signalAll();
    } finally {
      this.lock.unlock();
    }
  }

  /**
   * Returns an immutable snapshot of all recorded events.
   *
   * @return recorded events in arrival order
   */
  public List<Object> all() {
    return List.copyOf(this.recorded);
  }

  /**
   * Returns an immutable snapshot of recorded events assignable to {@code type}.
   *
   * @param type event type
   * @param <T>  event type
   * @return matching events in arrival order
   */
  public <T> List<T> ofType(final Class<T> type) {
    Objects.requireNonNull(type, "type must not be null");
    return this.recorded.stream()
        .filter(type::isInstance)
        .map(type::cast)
        .toList();
  }

  /**
   * Returns the total number of recorded events.
   *
   * @return event count
   */
  public int count() {
    return this.recorded.size();
  }

  /**
   * Returns the number of recorded events assignable to {@code type}.
   *
   * @param type event type
   * @return matching event count
   */
  public int count(final Class<?> type) {
    Objects.requireNonNull(type, "type must not be null");
    int total = 0;
    for (final Object event : this.recorded) {
      if (type.isInstance(event)) {
        total++;
      }
    }
    return total;
  }

  /**
   * Clears all recorded events.
   */
  public void clear() {
    this.lock.lock();
    try {
      this.recorded.clear();
    } finally {
      this.lock.unlock();
    }
  }

  /**
   * Waits until at least {@code minCount} events assignable to {@code type}
   * have been recorded.
   *
   * @param type     expected event type
   * @param minCount minimum number of matching events
   * @param timeout  maximum duration to wait
   * @param <T>      event type
   * @return matching recorded events
   */
  public <T> List<T> await(
      final Class<T> type,
      final int minCount,
      final Duration timeout
  ) {
    Objects.requireNonNull(type, "type must not be null");
    Objects.requireNonNull(timeout, "timeout must not be null");
    long remainingNanos = timeout.toNanos();
    this.lock.lock();
    try {
      while (this.count(type) < minCount) {
        if (remainingNanos <= 0L) {
          throw new AssertionError(
              String.format(
                  "Timed out after %s waiting for %d event(s) of type %s (observed %d)",
                  timeout, minCount, type.getName(), this.count(type)
              )
          );
        }
        remainingNanos = this.arrived.awaitNanos(remainingNanos);
      }
      return this.ofType(type);
    } catch (final InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new AssertionError("Interrupted while waiting for events of type " + type.getName(), interrupted);
    } finally {
      this.lock.unlock();
    }
  }

  /**
   * Waits for the first event assignable to {@code type} to be recorded.
   *
   * @param type    expected event type
   * @param timeout maximum duration to wait
   * @param <T>     event type
   * @return the first matching event
   */
  public <T> T awaitFirst(final Class<T> type, final Duration timeout) {
    return this.await(type, 1, timeout).getFirst();
  }

  /**
   * Asserts that at least one event assignable to {@code type} was recorded.
   *
   * @param type expected event type
   * @param <T>  event type
   * @return matching events
   */
  public <T> List<T> assertPublished(final Class<T> type) {
    final List<T> matches = this.ofType(type);
    if (matches.isEmpty()) {
      throw new AssertionError(
          String.format("Expected at least one event of type %s to be published, but recorded %s",
              type.getName(), this.recorded)
      );
    }
    return matches;
  }

  /**
   * Asserts that at least one event of {@code type} matches {@code predicate}.
   *
   * @param type      expected event type
   * @param predicate predicate to match
   * @param <T>       event type
   * @return the first matching event
   */
  public <T> T assertPublished(final Class<T> type, final Predicate<T> predicate) {
    Objects.requireNonNull(predicate, "predicate must not be null");
    for (final T event : this.ofType(type)) {
      if (predicate.test(event)) {
        return event;
      }
    }
    throw new AssertionError(
        String.format("No event of type %s matched the expected predicate (observed %s)",
            type.getName(), this.ofType(type))
    );
  }

  /**
   * Asserts that no event assignable to {@code type} was recorded.
   *
   * @param type unexpected event type
   */
  public void assertNotPublished(final Class<?> type) {
    final List<?> matches = this.ofType(type);
    if (!matches.isEmpty()) {
      throw new AssertionError(
          String.format("Expected no events of type %s to be published, but observed %s",
              type.getName(), matches)
      );
    }
  }

  /**
   * Waits until the attached {@link EventBus} becomes idle.
   *
   * @param timeout maximum duration to wait
   * @return {@code true} if idle before timeout
   */
  public boolean awaitIdle(final Duration timeout) {
    Objects.requireNonNull(timeout, "timeout must not be null");
    final EventBus bus = this.attachedBus;
    return bus == null || bus.awaitIdle(timeout);
  }
}
