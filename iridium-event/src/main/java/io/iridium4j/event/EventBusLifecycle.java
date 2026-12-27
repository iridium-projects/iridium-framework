package io.iridium4j.event;

import io.iridium4j.codegen.ServiceProvider;
import io.iridium4j.core.annotation.Internal;
import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.context.ApplicationContext;
import io.iridium4j.core.lifecycle.ApplicationLifecycle;

/**
 * Publishes {@link StartupEvent} and {@link ShutdownEvent} on the
 * {@link EventBus} and drains it during application shutdown or hot reload.
 */
@Internal
@ServiceProvider
public final class EventBusLifecycle implements ApplicationLifecycle {

  /**
   * Priority ensuring the event bus announces startup after default-priority
   * services (such as web servers) start, and shuts down before them.
   */
  public static final int PRIORITY = 100;

  private volatile EventBus activeBus;

  @Override
  public int priority() {
    return PRIORITY;
  }

  @Override
  public void start() {
    this.startBus(BeanPool.instance().find(EventBus.class).orElse(null));
  }

  @Override
  public void start(final ApplicationContext context) {
    this.startBus(context.find(EventBus.class).orElse(null));
  }

  @Override
  public void reload() {
    this.reloadBus(BeanPool.instance().find(EventBus.class).orElse(null));
  }

  @Override
  public void reload(final ApplicationContext context) {
    this.reloadBus(context.find(EventBus.class).orElse(null));
  }

  @Override
  public void stop() {
    this.stopBus(BeanPool.instance().find(EventBus.class).orElse(null));
  }

  @Override
  public void stop(final ApplicationContext context) {
    this.stopBus(context.find(EventBus.class).orElse(null));
  }

  private void startBus(final EventBus bus) {
    this.activeBus = bus;
    if (bus != null) {
      bus.publishSync(new StartupEvent());
    }
  }

  private void reloadBus(final EventBus next) {
    final EventBus previous = this.activeBus;
    this.activeBus = next;
    if (previous != null && previous != next) {
      previous.stop();
    }
  }

  private void stopBus(final EventBus current) {
    final EventBus previous = this.activeBus;
    this.activeBus = null;
    final EventBus target = current != null ? current : previous;
    if (target != null) {
      target.publishSync(new ShutdownEvent());
      target.stop();
    }

    if (previous != null && previous != target) {
      previous.stop();
    }
  }
}
