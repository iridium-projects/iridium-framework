package io.iridium4j.event.test;

import io.iridium4j.core.context.ApplicationContext;
import io.iridium4j.event.EventBus;
import io.iridium4j.event.EventDefinition;
import io.iridium4j.event.StartupEvent;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class EventRecorderTest {

  @Test
  void recordsAndResetsSyncAndAsyncEvents() {
    final EventBus bus = new EventBus(64, 1);
    final List<String> handled = new ArrayList<>();
    bus.register(EventDefinition.of(0, SampleEvent.class, e -> handled.add(e.name())));

    try (final EventRecorder recorder = new EventRecorder()) {
      recorder.attach(bus);
      bus.syncMode(true);
      bus.publish(new SampleEvent("first"));
      bus.publish(new SampleEvent("second"));

      assertEquals(List.of("first", "second"), handled);
      assertEquals(2, recorder.count(SampleEvent.class));
      assertEquals("second", recorder.assertPublished(SampleEvent.class, e -> "second".equals(e.name())).name());
      recorder.assertNotPublished(StartupEvent.class);

      recorder.resetForNextTest();
      assertEquals(0, recorder.count());
      assertThrows(AssertionError.class, () -> recorder.assertPublished(SampleEvent.class));
    } finally {
      bus.stop();
    }
  }

  @Test
  void customizerAttachesRecorderAndEnablesSyncModeOnApplicationContext() throws Exception {
    final EventContextCustomizer customizer = new EventContextCustomizer();
    final ApplicationContext.Builder builder = ApplicationContext.builder()
        .customizeBeans(pool -> pool.put("eventBus", new EventBus(64, 1)));
    customizer.customize(SyncAnnotatedHost.class, null, builder);

    try (final ApplicationContext context = builder.start()) {
      final EventBus bus = context.get(EventBus.class);
      final EventRecorder recorder = context.get(EventRecorder.class);

      assertTrue(bus.isSyncMode());
      bus.register(EventDefinition.of(0, SampleEvent.class, e -> {
      }));
      bus.publish(new SampleEvent("via-context"));

      assertEquals("via-context", recorder.awaitFirst(SampleEvent.class, Duration.ofSeconds(1)).name());
    }
  }

  private record SampleEvent(String name) {
  }

  @EventTest(sync = true)
  private static final class SyncAnnotatedHost {
  }
}
