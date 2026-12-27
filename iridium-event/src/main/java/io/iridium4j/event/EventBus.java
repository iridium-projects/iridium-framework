package io.iridium4j.event;

import io.iridium4j.config.Value;
import io.iridium4j.core.component.Component;
import io.iridium4j.core.component.Inject;
import io.iridium4j.core.result.Err;
import io.iridium4j.core.result.Ok;
import io.iridium4j.core.result.Result;
import io.iridium4j.core.result.Unit;
import io.iridium4j.event.exception.QueueOverflowException;
import io.iridium4j.event.exception.UnknownEventException;
import io.iridium4j.event.worker.EventDelivery;
import io.iridium4j.event.worker.EventWorker;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;
import org.jctools.queues.MpmcArrayQueue;

import java.lang.invoke.VarHandle;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Consumer;

/**
 * Dispatches events to the handlers registered on their event definitions.
 *
 * <p>Asynchronous events are enqueued into a shared bounded lock-free MPMC
 * queue and processed by a pool of worker threads, which are started lazily on
 * the first asynchronous {@link #publish(Object)} call. Synchronous events can
 * be dispatched immediately on the calling thread via
 * {@link #publishSync(Object)} without starting worker threads.
 */
@Slf4j
@Component
public final class EventBus {

  private static final long DEFAULT_SHUTDOWN_TIMEOUT_MS = 5_000L;
  private static final long INTERRUPT_GRACE_NANOS = 50_000_000L;
  private static final long CLOSED_BIT = Long.MIN_VALUE;
  private static final long IN_FLIGHT_MASK = ~CLOSED_BIT;

  private static final Result<Unit, QueueOverflowException> PUBLISHED = new Ok<>(Unit.INSTANCE);
  private static final Result<Unit, Exception> PUBLISHED_SYNC = new Ok<>(Unit.INSTANCE);
  private static final Result<Unit, QueueOverflowException> FULL = new Err<>(new QueueOverflowException());
  private static final Result<Unit, Exception> NULL_EVENT = new Err<>(new NullPointerException("event"));
  private static final Result<Unit, Exception> UNKNOWN = new Err<>(new UnknownEventException(Object.class));

  private final int queueSlots;
  private final int workerCount;
  private final long shutdownTimeoutMs;
  private final AtomicLong publishGate = new AtomicLong(0L);
  private final AtomicInteger parkedCount = new AtomicInteger(0);
  private final AtomicInteger wakeCursor = new AtomicInteger(0);
  private final Map<Class<?>, EventDefinition<?>> definitions = new ConcurrentHashMap<>();
  private final List<Consumer<Object>> listeners = new CopyOnWriteArrayList<>();
  private volatile AsyncRuntime runtime;
  private volatile boolean syncMode = false;

  /**
   * Creates an event bus with the default shutdown timeout whose async queue
   * and worker threads are initialized lazily on the first asynchronous
   * publish.
   *
   * @param queueSlots queue capacity; must be a power of two and at least 2
   * @param workers    number of workers, defaulting to available processors
   */
  public EventBus(final int queueSlots, final int workers) {
    this(queueSlots, workers, DEFAULT_SHUTDOWN_TIMEOUT_MS);
  }

  /**
   * Creates an event bus whose async queue and worker threads are initialized
   * lazily on the first asynchronous publish.
   *
   * @param queueSlots        queue capacity; must be a power of two and at least 2
   * @param workers           number of workers, defaulting to available processors
   * @param shutdownTimeoutMs maximum milliseconds {@link #stop()} waits for workers before interrupting
   */
  @Inject
  public EventBus(
    final @Value("${iridium.event.queueSlots:4096}") int queueSlots,
    final @Value("${iridium.event.workers:0}") int workers,
    final @Value("${iridium.event.shutdownTimeoutMs:5000}") long shutdownTimeoutMs
  ) {
    if (queueSlots < 2 || Integer.bitCount(queueSlots) != 1) {
      throw new IllegalArgumentException("queueSlots must be a power of two");
    }

    this.queueSlots = queueSlots;
    this.workerCount = workers < 1 ? Math.max(1, Runtime.getRuntime().availableProcessors()) : workers;
    this.shutdownTimeoutMs = shutdownTimeoutMs;
  }

  /**
   * Registers the definition used to dispatch events of its type, merging
   * handlers in priority order if a definition for the same type already
   * exists.
   *
   * @param definition the event definition
   * @param <E>        the event type
   */
  @SuppressWarnings("unchecked")
  public <E> void register(final EventDefinition<E> definition) {
    this.definitions.merge(
      definition.type(),
      definition,
      (existing, incoming) -> ((EventDefinition<E>) existing).merge((EventDefinition<E>) incoming)
    );
  }

  /**
   * Enables or disables synchronous dispatch for {@link #publish(Object)} and
   * {@link #publish(EventDefinition, Object)}. Primarily intended for tests.
   *
   * @param enabled {@code true} to route async publish calls synchronously
   */
  public void syncMode(final boolean enabled) {
    this.syncMode = enabled;
  }

  /**
   * Returns whether synchronous publish mode is enabled.
   *
   * @return {@code true} when async publish calls run synchronously
   */
  public boolean isSyncMode() {
    return this.syncMode;
  }

  /**
   * Registers a listener notified after each event is dispatched (synchronously
   * or asynchronously).
   *
   * @param listener the event listener
   */
  public void addListener(final Consumer<Object> listener) {
    Objects.requireNonNull(listener, "listener");
    this.listeners.add(listener);
  }

  /**
   * Removes a previously registered event listener.
   *
   * @param listener the event listener to remove
   */
  public void removeListener(final Consumer<Object> listener) {
    this.listeners.remove(listener);
  }

  /**
   * Notifies registered listeners about a dispatched event, isolating observer
   * failures so one failing listener never prevents subsequent observers from
   * receiving the event.
   *
   * @param event the dispatched event
   */
  public void notifyListeners(final Object event) {
    if (event == null || this.listeners.isEmpty()) {
      return;
    }

    for (final Consumer<Object> listener : this.listeners) {
      try {
        listener.accept(event);
      } catch (final Throwable failure) {
        log.error(
          "Event observer {} failed for event type {}",
          listener.getClass().getName(),
          event.getClass().getName(),
          failure
        );
      }
    }
  }

  /**
   * Blocks until the queue is empty and no worker is currently dispatching an
   * event, or until {@code timeout} elapses.
   *
   * @param timeout maximum duration to wait
   * @return {@code true} when idle before timeout, {@code false} otherwise
   */
  public boolean awaitIdle(final Duration timeout) {
    Objects.requireNonNull(timeout, "timeout");
    final AsyncRuntime active = this.runtime;
    if (active == null) {
      return true;
    }

    final long deadline = System.nanoTime() + Math.max(0L, timeout.toNanos());
    while (true) {
      if (this.isIdle(active)) {
        LockSupport.parkNanos(1_000_000L);
        if (this.isIdle(active)) {
          return true;
        }
      }

      if (System.nanoTime() >= deadline) {
        return false;
      }

      LockSupport.parkNanos(1_000_000L);
    }
  }

  private boolean isIdle(final AsyncRuntime active) {
    if (!active.queue().isEmpty()) {
      return false;
    }

    for (final EventWorker worker : active.workers()) {
      if (worker.isBusy()) {
        return false;
      }
    }

    return true;
  }

  /**
   * Publishes an event asynchronously using the definition registered for its
   * runtime type.
   *
   * @param event the event to publish
   * @return success, or an error when the event is null, unknown or the queue is full
   */
  public Result<Unit, Exception> publish(final Object event) {
    if (event == null) {
      return NULL_EVENT;
    }

    if (this.syncMode) {
      return this.publishSync(event);
    }

    final EventDefinition<?> definition = this.definitions.get(event.getClass());
    if (definition == null) {
      return UNKNOWN;
    }

    return this.offer(definition, event);
  }

  /**
   * Publishes an event asynchronously with an explicit definition.
   *
   * @param definition the event definition
   * @param event      the event to publish
   * @param <E>        the event type
   * @return success, or a queue overflow error
   */
  public <E> Result<Unit, QueueOverflowException> publish(final EventDefinition<E> definition, final E event) {
    if (this.syncMode) {
      this.publishSync(definition, event);
      return PUBLISHED;
    }

    return this.offer(definition, event);
  }

  /**
   * Dispatches an event synchronously on the calling thread in handler priority
   * order without starting async worker threads.
   *
   * @param event the event to dispatch
   * @return success, or an error when the event is null or has no registered definition
   */
  @SuppressWarnings("unchecked")
  public Result<Unit, Exception> publishSync(final Object event) {
    if (event == null) {
      return NULL_EVENT;
    }

    final EventDefinition<Object> definition = (EventDefinition<Object>) this.definitions.get(event.getClass());
    if (definition == null) {
      return UNKNOWN;
    }

    definition.dispatch(event);
    this.notifyListeners(event);
    return PUBLISHED_SYNC;
  }

  /**
   * Dispatches an event synchronously on the calling thread with an explicit
   * definition.
   *
   * @param definition the event definition
   * @param event      the event to dispatch
   * @param <E>        the event type
   */
  public <E> void publishSync(final EventDefinition<E> definition, final E event) {
    definition.dispatch(event);
    this.notifyListeners(event);
  }

  /**
   * Polls the shared queue into the given delivery.
   *
   * @param worker   the worker index
   * @param delivery the delivery to fill
   * @return {@code true} when an event was polled
   */
  public boolean poll(final int worker, final EventDelivery<?> delivery) {
    final AsyncRuntime active = this.runtime;
    return active != null && this.pollFrom(active.queue(), delivery);
  }

  /**
   * Stops the workers (if started) using the configured shutdown timeout and
   * drains any remaining queued events.
   */
  public void stop() {
    this.stop(Duration.ofMillis(Math.max(0L, this.shutdownTimeoutMs)));
  }

  /**
   * Stops the workers (if started), waiting up to {@code timeout} for active
   * workers to finish before interrupting them, and drains any remaining queued
   * events. Safe to invoke multiple times.
   *
   * @param timeout maximum duration to wait for workers to terminate cleanly
   */
  public void stop(final @NonNull Duration timeout) {
    if (!this.closePublishGate()) {
      return;
    }

    while ((this.publishGate.get() & IN_FLIGHT_MASK) != 0L) {
      Thread.onSpinWait();
    }

    final AsyncRuntime active = this.runtime;
    if (active == null) {
      return;
    }

    final EventWorker[] activeWorkers = active.workers();
    for (final EventWorker worker : activeWorkers) {
      worker.stop();
    }

    final long timeoutNanos = timeout.isNegative() ? 0L : timeout.toNanos();
    final long deadline = System.nanoTime() + timeoutNanos;
    for (final EventWorker worker : activeWorkers) {
      if (!worker.isAlive()) {
        continue;
      }

      final long remaining = deadline - System.nanoTime();
      if (remaining <= 0L) {
        break;
      }
      worker.join(remaining);
    }

    this.interruptStuckWorkers(activeWorkers, timeout);
    this.drainRemaining(active.queue());
  }

  @SuppressWarnings({ "unchecked", "rawtypes" })
  private Result offer(final EventDefinition<?> definition, final Object event) {
    if (!this.tryEnterPublish()) {
      return FULL;
    }

    try {
      final AsyncRuntime active = this.ensureStarted();
      if (!active.queue().offer(new QueuedEvent(definition, event))) {
        return FULL;
      }

      this.wakeIdleWorker(active.workers());
      return PUBLISHED;
    } finally {
      this.publishGate.decrementAndGet();
    }
  }

  private boolean tryEnterPublish() {
    while (true) {
      final long state = this.publishGate.get();
      if (state < 0L) {
        return false;
      }

      if (this.publishGate.compareAndSet(state, state + 1L)) {
        return true;
      }
    }
  }

  private boolean closePublishGate() {
    while (true) {
      final long state = this.publishGate.get();
      if (state < 0L) {
        return false;
      }

      if (this.publishGate.compareAndSet(state, state | CLOSED_BIT)) {
        return true;
      }
    }
  }

  private AsyncRuntime ensureStarted() {
    final AsyncRuntime existing = this.runtime;
    if (existing != null) {
      return existing;
    }

    synchronized (this) {
      final AsyncRuntime locked = this.runtime;
      if (locked != null) {
        return locked;
      }

      final MpmcArrayQueue<QueuedEvent> queue = new MpmcArrayQueue<>(this.queueSlots);
      final EventWorker[] startedWorkers = this.startWorkers(queue, this.workerCount);
      final AsyncRuntime created = new AsyncRuntime(queue, startedWorkers);
      this.runtime = created;
      return created;
    }
  }

  private EventWorker[] startWorkers(final MpmcArrayQueue<QueuedEvent> queue, final int count) {
    final EventWorker[] started = new EventWorker[count];
    for (int i = 0; i < count; i++) {
      final EventWorker worker = new EventWorker(
        this,
        i,
        delivery -> this.pollFrom(queue, delivery),
        this.parkedCount
      );
      final Thread thread = new Thread(worker, "iridium-event-" + i);
      thread.setDaemon(true);
      worker.bind(thread);
      thread.start();
      started[i] = worker;
    }

    return started;
  }

  private boolean pollFrom(final MpmcArrayQueue<QueuedEvent> queue, final EventDelivery<?> delivery) {
    final QueuedEvent queued = queue.poll();
    if (queued == null) {
      return false;
    }

    delivery.take(queued.definition(), queued.event());
    return true;
  }

  private void wakeIdleWorker(final EventWorker[] activeWorkers) {
    VarHandle.fullFence();
    if (this.parkedCount.get() <= 0) {
      return;
    }

    final int len = activeWorkers.length;
    final int start = Math.floorMod(this.wakeCursor.getAndIncrement(), len);
    for (int i = 0; i < len; i++) {
      final EventWorker candidate = activeWorkers[(start + i) % len];
      if (candidate.tryWake()) {
        return;
      }
    }
  }

  private void interruptStuckWorkers(final EventWorker[] activeWorkers, final Duration timeout) {
    final List<EventWorker> stuck = new ArrayList<>();
    for (final EventWorker worker : activeWorkers) {
      if (worker.isAlive()) {
        stuck.add(worker);
      }
    }

    if (stuck.isEmpty()) {
      return;
    }

    log.warn(
      "EventBus shutdown timed out after {} ms with {} worker(s) still running; interrupting stuck workers",
      timeout.toMillis(),
      stuck.size()
    );

    for (final EventWorker worker : stuck) {
      worker.interrupt();
    }

    final long graceDeadline = System.nanoTime() + INTERRUPT_GRACE_NANOS;
    for (final EventWorker worker : stuck) {
      final long remaining = graceDeadline - System.nanoTime();
      if (remaining <= 0L) {
        break;
      }
      worker.join(remaining);
    }
  }

  private void drainRemaining(final MpmcArrayQueue<QueuedEvent> queue) {
    QueuedEvent queued;
    while ((queued = queue.poll()) != null) {
      try {
        queued.dispatch();
        this.notifyListeners(queued.event());
      } catch (final Throwable failure) {
        log.error(
          "Failed to drain queued event {}",
          queued.event() != null ? queued.event().getClass().getName() : "null",
          failure
        );
      }
    }
  }

  private record QueuedEvent(EventDefinition<?> definition, Object event) {

    @SuppressWarnings("unchecked")
    void dispatch() {
      ((EventDefinition<Object>) this.definition).dispatch(this.event);
    }
  }

  private record AsyncRuntime(MpmcArrayQueue<QueuedEvent> queue, EventWorker[] workers) {
  }
}
