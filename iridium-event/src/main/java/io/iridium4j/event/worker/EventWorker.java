package io.iridium4j.event.worker;

import io.iridium4j.event.EventBus;
import lombok.extern.slf4j.Slf4j;

import java.lang.invoke.VarHandle;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Predicate;

/**
 * Runs a worker thread that polls and dispatches events from the shared event
 * bus queue.
 */
@Slf4j
public final class EventWorker implements Runnable {

  private final EventBus eventBus;
  private final int index;
  private final Predicate<EventDelivery<?>> poller;
  private final AtomicInteger parkedCount;
  private final AtomicBoolean parked = new AtomicBoolean(false);
  private final EventDelivery<?> delivery = new EventDelivery<>();
  private volatile boolean running = true;
  private volatile boolean busy = false;
  private volatile Thread thread;

  /**
   * Creates a worker polling from {@code eventBus}.
   *
   * @param eventBus the owning event bus
   * @param index    the worker index
   */
  public EventWorker(final EventBus eventBus, final int index) {
    this(
      eventBus,
      index,
      delivery -> eventBus.poll(index, delivery),
      new AtomicInteger()
    );
  }

  /**
   * Creates a worker polling from a dedicated queue predicate and sharing the
   * bus-wide parked worker counter.
   *
   * @param eventBus    the owning event bus
   * @param index       the worker index
   * @param poller      polling predicate populating the reusable delivery
   * @param parkedCount shared bus-wide count of parked workers
   */
  public EventWorker(
    final EventBus eventBus,
    final int index,
    final Predicate<EventDelivery<?>> poller,
    final AtomicInteger parkedCount
  ) {
    this.eventBus = Objects.requireNonNull(eventBus, "eventBus");
    this.index = index;
    this.poller = Objects.requireNonNull(poller, "poller");
    this.parkedCount = Objects.requireNonNull(parkedCount, "parkedCount");
  }

  /**
   * Binds the worker to its thread.
   *
   * @param thread the thread running the worker
   */
  public void bind(final Thread thread) {
    this.thread = thread;
  }

  /**
   * Attempts to claim and wake this worker if it is currently marked parked.
   *
   * @return {@code true} when this call transitioned the worker from parked to
   *         awake and unparked its thread
   */
  public boolean tryWake() {
    if (this.parked.compareAndSet(true, false)) {
      this.parkedCount.decrementAndGet();
      LockSupport.unpark(this.thread);
      return true;
    }

    return false;
  }

  /**
   * Wakes the worker thread unconditionally.
   */
  public void wake() {
    this.clearParked();
    LockSupport.unpark(this.thread);
  }

  /**
   * Signals the worker to stop and wakes it if parked.
   */
  public void stop() {
    this.running = false;
    this.clearParked();
    LockSupport.unpark(this.thread);
  }

  /**
   * Interrupts the underlying worker thread if bound.
   */
  public void interrupt() {
    final Thread activeThread = this.thread;
    if (activeThread != null) {
      activeThread.interrupt();
    }
  }

  /**
   * Reports whether the underlying worker thread is still alive.
   *
   * @return {@code true} when bound and alive
   */
  public boolean isAlive() {
    final Thread activeThread = this.thread;
    return activeThread != null && activeThread.isAlive();
  }

  /**
   * Waits indefinitely for the worker thread to terminate.
   */
  public void join() {
    final Thread activeThread = this.thread;
    if (activeThread == null) {
      return;
    }

    try {
      activeThread.join();
    } catch (final InterruptedException interrupted) {
      Thread.currentThread().interrupt();
    }
  }

  /**
   * Waits up to {@code timeoutNanos} nanoseconds for the worker thread to
   * terminate.
   *
   * @param timeoutNanos maximum wait duration in nanoseconds
   * @return {@code true} if the worker thread has terminated
   */
  public boolean join(final long timeoutNanos) {
    final Thread activeThread = this.thread;
    if (activeThread == null || !activeThread.isAlive()) {
      return true;
    }
    if (timeoutNanos <= 0L) {
      return !activeThread.isAlive();
    }

    final long millis = timeoutNanos / 1_000_000L;
    final int nanos = (int) (timeoutNanos % 1_000_000L);
    try {
      activeThread.join(millis, nanos);
    } catch (final InterruptedException interrupted) {
      Thread.currentThread().interrupt();
    }

    return !activeThread.isAlive();
  }

  /**
   * Returns whether this worker is currently dispatching an event.
   *
   * @return {@code true} while dispatching
   */
  public boolean isBusy() {
    return this.busy;
  }

  /**
   * Polls and dispatches events until the worker is stopped.
   */
  @Override
  public void run() {
    try {
      while (this.running) {
        if (this.poller.test(this.delivery)) {
          this.dispatch(this.delivery);
          continue;
        }

        this.parkedCount.incrementAndGet();
        this.parked.set(true);
        VarHandle.fullFence();

        if (!this.running || this.poller.test(this.delivery)) {
          this.clearParked();
          if (this.delivery.pending()) {
            this.dispatch(this.delivery);
          }
          continue;
        }

        LockSupport.park(this);
        this.clearParked();
      }
    } finally {
      this.clearParked();
    }
  }

  private void clearParked() {
    if (this.parked.compareAndSet(true, false)) {
      this.parkedCount.decrementAndGet();
    }
  }

  private void dispatch(final EventDelivery<?> published) {
    this.busy = true;
    final Object payload = published.event();
    try {
      published.dispatch();
      this.eventBus.notifyListeners(payload);
    } catch (final Throwable failure) {
      log.error(
        "Event worker {} failed while dispatching event {}",
        this.index,
        payload != null ? payload.getClass().getName() : "null",
        failure
      );
    } finally {
      this.busy = false;
    }
  }
}
