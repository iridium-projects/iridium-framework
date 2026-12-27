package io.iridium4j.core.context;

import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.lifecycle.ApplicationLifecycle;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ApplicationContextTest {

  @Test
  void isolatesBeanPoolsAcrossConcurrentContexts() {
    try (final ApplicationContext first = ApplicationContext.builder()
            .lifecycles(false)
            .customizeBeans(pool -> pool.put("marker", "one"))
            .start();
        final ApplicationContext second = ApplicationContext.builder()
            .lifecycles(false)
            .customizeBeans(pool -> pool.put("marker", "two"))
            .start()) {
      assertNotSame(first.beans(), second.beans());
      assertNotSame(first.beans(), BeanPool.instance());
      assertSame(first, first.get(ApplicationContext.class));
      assertSame(second, second.get(ApplicationContext.class));
      assertSame(first.beans(), first.get(BeanPool.class));
      assertEquals("one", first.get("marker"));
      assertEquals("two", second.get("marker"));
    }
  }

  @Test
  void composesLifecycleFiltersBeanCustomizersAndAfterStartHooks() {
    final List<String> events = new ArrayList<>();
    final AtomicReference<ApplicationContext> seenContext = new AtomicReference<>();

    try (final ApplicationContext ctx = ApplicationContext.builder()
        .customizeBeans(pool -> {
          pool.put("alpha", new RecordingLifecycle("alpha", -10, events, seenContext));
          pool.put("beta", new RecordingLifecycle("beta", 10, events, seenContext));
          pool.put("skipped", new RecordingLifecycle("skipped", 0, events, seenContext));
        })
        .customizeBeans(pool -> pool.put("extra", "value"))
        .lifecycleFilter(lc -> !(lc instanceof final RecordingLifecycle rec && "skipped".equals(rec.name)))
        .afterStart(context -> events.add("afterStart:" + context.get("extra")))
        .start()) {
      assertSame(ctx, seenContext.get());
      assertFalse(ctx.isClosed());
      assertEquals(List.of("start:alpha", "start:beta", "afterStart:value"), events);
    }

    assertEquals(List.of("start:alpha", "start:beta", "afterStart:value", "stop:beta", "stop:alpha"), events);
  }

  @Test
  void rollsBackStartedLifecyclesWhenStartupFails() {
    final List<String> events = new ArrayList<>();
    final IllegalStateException boom = new IllegalStateException("startup failed");

    final IllegalStateException thrown = assertThrows(IllegalStateException.class, () ->
        ApplicationContext.builder()
            .customizeBeans(pool -> {
              pool.put("first", new RecordingLifecycle("first", -10, events, new AtomicReference<>()));
              pool.put("failing", new ApplicationLifecycle() {
                @Override
                public int priority() {
                  return 10;
                }

                @Override
                public void start(final ApplicationContext context) {
                  events.add("start:failing");
                  throw boom;
                }
              });
            })
            .start()
    );

    assertSame(boom, thrown);
    assertEquals(List.of("start:first", "start:failing", "stop:first"), events);
  }

  @Test
  void overridesBeanBeforeReadyAndClosesIdempotently() {
    final List<String> events = new ArrayList<>();
    final ApplicationContext ctx = ApplicationContext.builder()
        .customizeBeans(pool -> pool.register("greeting", String.class, () -> "original"))
        .override(String.class, "overridden")
        .customizeBeans(pool -> pool.put("lc", new RecordingLifecycle("lc", 0, events, new AtomicReference<>())))
        .start();

    assertEquals("overridden", ctx.get(String.class));
    ctx.close();
    ctx.close();
    assertTrue(ctx.isClosed());
    assertEquals(List.of("start:lc", "stop:lc"), events);
  }

  private record RecordingLifecycle(
      String name,
      int priority,
      List<String> events,
      AtomicReference<ApplicationContext> seenContext
  ) implements ApplicationLifecycle {

    @Override
    public void start(final ApplicationContext context) {
      this.seenContext.set(context);
      this.events.add("start:" + this.name);
    }

    @Override
    public void stop(final ApplicationContext context) {
      this.events.add("stop:" + this.name);
    }
  }
}
