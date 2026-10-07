package cc.asylum.iridium.event.worker;

import cc.asylum.iridium.event.EventBus;

import java.util.concurrent.locks.LockSupport;

public final class EventWorker implements Runnable {

  private final EventBus eventBus;
  private final int index;
  private final EventDelivery<?> delivery = new EventDelivery<>();
  private volatile boolean running = true;
  private Thread thread;

  public EventWorker(final EventBus eventBus, final int index) {
    this.eventBus = eventBus;
    this.index = index;
  }

  public void bind(final Thread thread) {
    this.thread = thread;
  }

  public void wake() {
    LockSupport.unpark(thread);
  }

  public void stop() {
    running = false;
    LockSupport.unpark(thread);
  }

  public void join() {
    try {
      thread.join();
    } catch (final InterruptedException interrupted) {
      Thread.currentThread().interrupt();
    }
  }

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
    try {
      published.dispatch();
    } catch (final RuntimeException ignored) {
    }
  }
}
