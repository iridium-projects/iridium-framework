package io.iridium4j.event.worker;

import io.iridium4j.event.EventBus;

import java.util.concurrent.locks.LockSupport;

/**
 * Runs a worker thread that polls and dispatches events from the bus.
 */
public final class EventWorker implements Runnable {

  private final EventBus eventBus;
  private final int index;
  private final EventDelivery<?> delivery = new EventDelivery<>();
  private volatile boolean running = true;
  private volatile boolean busy = false;
  private Thread thread;

  /**
   * Creates a worker for the given lane.
   *
   * @param eventBus the owning event bus
   * @param index the worker index
   */
  public EventWorker(final EventBus eventBus, final int index) {
    this.eventBus = eventBus;
    this.index = index;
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
   * Wakes the worker thread.
   */
  public void wake() {
    LockSupport.unpark(thread);
  }

  /**
   * Stops the worker and wakes it if parked.
   */
  public void stop() {
    running = false;
    LockSupport.unpark(thread);
  }

  /**
   * Waits for the worker thread to terminate.
   */
  public void join() {
    try {
      thread.join();
    } catch (final InterruptedException interrupted) {
      Thread.currentThread().interrupt();
    }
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
    while (running) {
      if (eventBus.poll(index, delivery)) {
        dispatch(delivery);
        continue;
      }

      eventBus.arrived(index);
      if (eventBus.poll(index, delivery) || !running) {
        eventBus.left(index);
        if (delivery.pending()) {
          dispatch(delivery);
        }
        continue;
      }

      LockSupport.park();
      eventBus.left(index);
    }
  }

  private void dispatch(final EventDelivery<?> published) {
    this.busy = true;
    final Object payload = published.event();
    try {
      published.dispatch();
      this.eventBus.notifyListeners(payload);
    } catch (final RuntimeException ignored) {
    } finally {
      this.busy = false;
    }
  }
}
