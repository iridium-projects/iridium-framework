package cc.asylum.iridium.event.worker;

import cc.asylum.iridium.event.EventBus;

import java.util.concurrent.locks.LockSupport;

public final class EventWorker implements Runnable {

  private final EventBus eventBus;
  private volatile boolean running = true;
  private Thread thread;

  public EventWorker(final EventBus eventBus) {
    this.eventBus = eventBus;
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
      final EventDelivery<?> delivery = eventBus.poll();
      if (delivery != null) {
        dispatch(delivery);
        continue;
      }

      eventBus.arrived();
      final EventDelivery<?> raced = eventBus.poll();
      if (raced != null || !running) {
        eventBus.left();
        if (raced != null) {
          dispatch(raced);
        }
        continue;
      }

      LockSupport.park();
      eventBus.left();
    }
  }

  private void dispatch(final EventDelivery<?> delivery) {
    try {
      delivery.dispatch();
    } catch (final RuntimeException ignored) {
    }
  }
}
