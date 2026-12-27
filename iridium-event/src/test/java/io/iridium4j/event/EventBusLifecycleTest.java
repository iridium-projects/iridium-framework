package io.iridium4j.event;

import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.context.ApplicationContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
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
    this.lifecycle.start();
    this.lifecycle.reload();
    this.lifecycle.stop();
  }

  @Test
  void startPublishesStartupEventSynchronously() {
    final AtomicBoolean started = new AtomicBoolean();
    final EventBus bus = new EventBus(64, 1);
    bus.register(EventDefinition.of(0, StartupEvent.class, event -> started.set(true)));
    BeanPool.instance().put("eventBus", bus);

    this.lifecycle.start();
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
      EventHandler.of(-1, event -> seen[order.getAndIncrement()] = 1)
    ));
    BeanPool.instance().put("eventBus", bus);

    this.lifecycle.stop();
    assertEquals(1, seen[0]);
    assertEquals(2, seen[1]);
    assertTrue(bus.publish(new ShutdownEvent()).isErr());
  }

  @Test
  void reloadStopsPreviousEventBusAndTracksReplacement() throws Exception {
    final EventBus first = new EventBus(64, 1);
    final CountDownLatch firstDelivered = new CountDownLatch(1);
    first.register(EventDefinition.of(0, PingEvent.class, event -> firstDelivered.countDown()));

    final EventBus second = new EventBus(64, 1);
    final CountDownLatch secondDelivered = new CountDownLatch(1);
    second.register(EventDefinition.of(0, PingEvent.class, event -> secondDelivered.countDown()));

    BeanPool.instance().put("eventBus", first);
    this.lifecycle.start();
    assertTrue(first.publish(new PingEvent()).isOk());
    assertTrue(firstDelivered.await(5, TimeUnit.SECONDS));

    // Replacing EventBus on reload stops the previous bus and keeps the new one active
    BeanPool.instance().put("eventBus", second);
    this.lifecycle.reload();

    assertTrue(first.publish(new PingEvent()).isErr());
    assertTrue(second.publish(new PingEvent()).isOk());
    assertTrue(secondDelivered.await(5, TimeUnit.SECONDS));

    // Reloading with the exact same bus instance leaves it active
    this.lifecycle.reload();
    assertTrue(second.publish(new PingEvent()).isOk());
    assertTrue(second.awaitIdle(Duration.ofSeconds(5)));

    this.lifecycle.stop();
    assertTrue(second.publish(new PingEvent()).isErr());
  }

  @Test
  void reloadWithApplicationContextStopsPreviousEventBus() throws Exception {
    final BeanPool pool = BeanPool.create();
    final ApplicationContext context = ApplicationContext.wrap(pool);

    final EventBus first = new EventBus(64, 1);
    first.register(EventDefinition.of(0, PingEvent.class, event -> {
    }));
    final EventBus second = new EventBus(64, 1);
    second.register(EventDefinition.of(0, PingEvent.class, event -> {
    }));

    pool.put("eventBus", first);
    this.lifecycle.start(context);
    assertTrue(first.publish(new PingEvent()).isOk());
    assertTrue(first.awaitIdle(Duration.ofSeconds(5)));

    pool.put("eventBus", second);
    this.lifecycle.reload(context);

    assertTrue(first.publish(new PingEvent()).isErr());
    assertTrue(second.publish(new PingEvent()).isOk());

    this.lifecycle.stop(context);
    assertTrue(second.publish(new PingEvent()).isErr());
  }

  private record PingEvent() {
  }
}
