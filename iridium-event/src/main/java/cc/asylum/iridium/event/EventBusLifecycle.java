package cc.asylum.iridium.event;

import cc.asylum.iridium.codegen.ServiceProvider;
import cc.asylum.iridium.core.annotation.Internal;
import cc.asylum.iridium.core.bean.BeanPool;
import cc.asylum.iridium.core.lifecycle.ApplicationLifecycle;

/**
 * Publishes {@link StartupEvent} and {@link ShutdownEvent} on the
 * {@link EventBus} and drains it during application shutdown.
 */
@Internal
@ServiceProvider
public final class EventBusLifecycle implements ApplicationLifecycle {

  /**
   * Priority ensuring the event bus announces startup after default-priority
   * services (such as web servers) start, and shuts down before them.
   */
  public static final int PRIORITY = 100;

  @Override
  public int priority() {
    return PRIORITY;
  }

  @Override
  public void start() {
    BeanPool.instance().find(EventBus.class)
        .ifPresent(bus -> bus.publishSync(new StartupEvent()));
  }

  @Override
  public void stop() {
    BeanPool.instance().find(EventBus.class).ifPresent(bus -> {
      bus.publishSync(new ShutdownEvent());
      bus.stop();
    });
  }
}
