package cc.asylum.iridium.event;

import cc.asylum.iridium.core.bean.BeanPool;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class EventBusLifecycleTest {

  private final EventBusLifecycle lifecycle = new EventBusLifecycle();

  @AfterEach
  void clearBeans() {
    BeanPool.instance().clear();
  }

  @Test
  void startAndStopAreNoOpsWithoutEventBus() {
    lifecycle.start();
    lifecycle.stop();
  }

  @Test
  void startPublishesStartupEventSynchronously() {
    final AtomicBoolean started = new AtomicBoolean();
    final EventBus bus = new EventBus(64, 1);
    bus.register(EventDefinition.of(0, StartupEvent.class, event -> started.set(true)));
    BeanPool.instance().put("eventBus", bus);

    lifecycle.start();
    assertTrue(started.get());
    bus.stop();
  }

  @Test
  void stopPublishesShutdownEventByPriorityAndStopsBus() {
    final AtomicInteger order = new AtomicInteger();
    final int[] seen = new int[2];
    final EventBus bus = new EventBus(64, 1);
    bus.register(EventDefinition.of(
        0,
        ShutdownEvent.class,
        event -> seen[order.getAndIncrement()] = 2,
        EventHandler.of(-1, event -> seen[order.getAndIncrement()] = 1)));
    BeanPool.instance().put("eventBus", bus);

    lifecycle.stop();
    assertEquals(1, seen[0]);
    assertEquals(2, seen[1]);
    assertTrue(bus.publish(new ShutdownEvent()).isErr());
  }
}
