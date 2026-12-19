package cc.asylum.iridium.event;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class EventBusTest {

  @Test
  void publishSyncMergesDefinitionsAndRunsInPriorityOrder() {
    final EventBus bus = new EventBus(64, 1);
    final List<String> order = new ArrayList<>();

    bus.register(EventDefinition.of(
        0,
        ShutdownEvent.class,
        EventHandler.of(1000, event -> order.add("last")),
        event -> order.add("default-a")));

    bus.register(EventDefinition.of(
        0,
        ShutdownEvent.class,
        EventHandler.of(-10, event -> order.add("first")),
        event -> order.add("default-b")));

    assertTrue(bus.publishSync(new ShutdownEvent()).isOk());
    assertEquals(List.of("first", "default-a", "default-b", "last"), order);

    // Stopping a bus that only ever dispatched synchronously should be a clean no-op
    bus.stop();
  }

  @Test
  void publishStartsWorkersLazilyAndDrainsOnStop() throws Exception {
    final EventBus bus = new EventBus(64, 1);
    final CountDownLatch delivered = new CountDownLatch(1);
    bus.register(EventDefinition.of(0, StartupEvent.class, event -> delivered.countDown()));

    assertTrue(bus.publish(new StartupEvent()).isOk());
    assertTrue(delivered.await(5, TimeUnit.SECONDS));

    bus.stop();
  }
}
