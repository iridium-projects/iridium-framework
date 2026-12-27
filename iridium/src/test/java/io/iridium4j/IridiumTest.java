package io.iridium4j;

import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.lifecycle.ApplicationLifecycle;
import io.iridium4j.core.lifecycle.FatalErrorHandler;
import io.iridium4j.event.EventBus;
import io.iridium4j.event.EventBusLifecycle;
import io.iridium4j.event.EventDefinition;
import io.iridium4j.event.StartupEvent;
import io.iridium4j.log.LogLevels;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mockStatic;

final class IridiumTest {

  private final List<Iridium> apps = new ArrayList<>();

  @AfterEach
  void tearDown() {
    this.apps.forEach(Iridium::close);
    this.apps.clear();
    BeanPool.instance().clear();
  }

  @Test
  void startsLifecyclesInPriorityOrderAndStopsInReverseOrder() {
    final List<String> order = new ArrayList<>();
    final EventBus bus = new EventBus(64, 1);
    bus.register(EventDefinition.of(0, StartupEvent.class, event -> order.add("startup-event")));

    final BeanPool realPool = BeanPool.instance();
    realPool.put("eventBus", bus);
    realPool.put("late", new RecordingLifecycle("late", 50, order));
    realPool.put("early", new RecordingLifecycle("early", -50, order));

    final Iridium app = this.track(new Iridium("--env=test"));
    try {
      this.withMockedRuntime(realPool, () -> {
        app.run();
        assertSame(app, realPool.find(Iridium.class).orElseThrow());
        app.stop();
        app.stop();
      });
    } finally {
      bus.stop();
    }

    assertEquals(
      List.of("start:early", "start:late", "startup-event", "stop:late", "stop:early"),
      order
    );
  }

  @Test
  void blocksUntilStoppedWhenLifecycleRequestsKeepAlive() throws Exception {
    final List<String> order = new CopyOnWriteArrayList<>();
    final CountDownLatch started = new CountDownLatch(1);
    final BeanPool realPool = BeanPool.instance();
    realPool.put("keeper", new LatchLifecycle("keeper", started, order));

    final Iridium app = this.track(new Iridium());
    final Thread runner = new Thread(() -> this.withMockedRuntime(realPool, app::run));
    runner.start();

    assertTrue(started.await(5, TimeUnit.SECONDS));
    Thread.sleep(50);
    assertTrue(runner.isAlive());

    app.stop();
    runner.join(2_000L);
    assertFalse(runner.isAlive());
    assertEquals(List.of("start:keeper", "stop:keeper"), order);
  }

  @Test
  void rollsBackStartedLifecyclesInReverseOrderOnFailure() {
    final List<String> order = new ArrayList<>();
    final IllegalStateException cause = new IllegalStateException("boom");
    final BeanPool realPool = BeanPool.instance();
    realPool.put("first", new RecordingLifecycle("first", -10, order));
    realPool.put("second", new RecordingLifecycle("second", 0, order));
    realPool.put("failing", new FailingLifecycle(10, cause, order));

    final Iridium app = this.track(new Iridium());
    this.withMockedRuntime(realPool, () -> {
      final IllegalStateException thrown = assertThrows(IllegalStateException.class, app::run);
      assertSame(cause, thrown);
    });

    assertEquals(
      List.of("start:first", "start:second", "start:failing", "stop:second", "stop:first"),
      order
    );
  }

  @Test
  void rollsBackAndRethrowsErrorWithSuppressedRollbackFailure() {
    final List<String> order = new ArrayList<>();
    final AssertionError startupError = new AssertionError("fatal startup error");
    final IllegalStateException rollbackError = new IllegalStateException("rollback error");
    final BeanPool realPool = BeanPool.instance();
    realPool.put("first", new RecordingLifecycle("first", -10, order));
    realPool.put("second", new FailingStopLifecycle("second", 0, rollbackError, order));
    realPool.put("failing", new ThrowableFailingLifecycle(10, startupError, order));

    final Iridium app = this.track(new Iridium());
    this.withMockedRuntime(realPool, () -> {
      final AssertionError thrown = assertThrows(AssertionError.class, app::run);
      assertSame(startupError, thrown);
      assertEquals(1, thrown.getSuppressed().length);
      assertSame(rollbackError, thrown.getSuppressed()[0]);
    });

    assertEquals(
      List.of("start:first", "start:second", "start:failing", "stop:second", "stop:first"),
      order
    );
  }

  @Test
  void rollsBackAndRethrowsSneakyCheckedExceptionOnStartupFailure() {
    final List<String> order = new ArrayList<>();
    final IOException checked = new IOException("missing revocation list");
    final BeanPool realPool = BeanPool.instance();
    realPool.put("first", new RecordingLifecycle("first", -10, order));
    realPool.put("second", new RecordingLifecycle("second", 0, order));
    realPool.put("failing", new ThrowableFailingLifecycle(10, checked, order));

    final Iridium app = this.track(new Iridium());
    this.withMockedRuntime(realPool, () -> {
      final IOException thrown = assertThrows(IOException.class, app::run);
      assertSame(checked, thrown);
    });

    assertEquals(
      List.of("start:first", "start:second", "start:failing", "stop:second", "stop:first"),
      order
    );
  }

  @Test
  void stopDuringStartupWaitsForCurrentStepStopsStartedLifecyclesAndSkipsRemaining() throws Exception {
    final List<String> order = new CopyOnWriteArrayList<>();
    final CountDownLatch inSecondStart = new CountDownLatch(1);
    final CountDownLatch allowSecondFinish = new CountDownLatch(1);
    final BeanPool realPool = BeanPool.instance();
    realPool.put("first", new RecordingLifecycle("first", -10, order));
    realPool.put("second", new BlockingStartLifecycle("second", 0, inSecondStart, allowSecondFinish, order));
    realPool.put("third", new RecordingLifecycle("third", 10, order));

    final Iridium app = this.track(Iridium.builder().banner(false).shutdownHook(false).build());
    final AtomicReference<Throwable> startFailure = new AtomicReference<>();
    final Thread starter = new Thread(() -> {
      try {
        this.withMockedPoolOnly(realPool, app::start);
      } catch (final Throwable caught) {
        startFailure.set(caught);
      }
    });
    starter.start();

    assertTrue(inSecondStart.await(5, TimeUnit.SECONDS));

    final CountDownLatch stopFinished = new CountDownLatch(1);
    final Thread stopper = new Thread(() -> {
      app.stop();
      stopFinished.countDown();
    });
    stopper.start();

    // Stop must wait for the in-progress startup step rather than skipping it
    assertFalse(stopFinished.await(50, TimeUnit.MILLISECONDS));

    allowSecondFinish.countDown();
    starter.join(5_000L);
    stopper.join(5_000L);

    assertTrue(stopFinished.await(5, TimeUnit.SECONDS));
    assertNull(startFailure.get());
    assertEquals(
      List.of("start:first", "start:second", "stop:second", "stop:first"),
      order
    );
  }

  @Test
  void stopFromHookShutsDownLoggingAfterLifecycleStopsWhileProgrammaticStopDoesNot() {
    final List<String> order = new CopyOnWriteArrayList<>();
    final BeanPool realPool = BeanPool.instance();
    realPool.put("svc", new RecordingLifecycle("svc", 0, order));

    final Iridium programmaticApp = this.track(Iridium.builder().banner(false).shutdownHook(false).build());
    final Iridium hookApp = this.track(Iridium.builder().banner(false).shutdownHook(false).build());

    try (MockedStatic<LogLevels> logLevels = mockStatic(LogLevels.class)) {
      logLevels.when(LogLevels::shutdown).thenAnswer(invocation -> {
        order.add("log:shutdown");
        return null;
      });

      this.withMockedPoolOnly(realPool, () -> {
        programmaticApp.start();
        programmaticApp.stop();
      });

      assertEquals(List.of("start:svc", "stop:svc"), order);
      logLevels.verifyNoInteractions();

      order.clear();
      this.withMockedPoolOnly(realPool, () -> {
        hookApp.start();
        hookApp.stopFromHook();
      });

      assertEquals(List.of("start:svc", "stop:svc", "log:shutdown"), order);
      logLevels.verify(LogLevels::shutdown);
    }
  }

  @Test
  void reloadStopsPreviousEventBusWorkersWithoutLeakingThreads() throws Exception {
    final Set<Thread> firstWorkers = ConcurrentHashMap.newKeySet();
    final CountDownLatch firstDelivered = new CountDownLatch(1);
    final EventBus firstBus = new EventBus(64, 2);
    firstBus.register(EventDefinition.of(0, WorkerPing.class, event -> {
      firstWorkers.add(Thread.currentThread());
      firstDelivered.countDown();
    }));

    final CountDownLatch secondDelivered = new CountDownLatch(1);
    final EventBus secondBus = new EventBus(64, 2);
    secondBus.register(EventDefinition.of(0, WorkerPing.class, event -> secondDelivered.countDown()));

    final BeanPool realPool = BeanPool.instance();
    realPool.put("eventBus", firstBus);

    final AtomicInteger initCount = new AtomicInteger();
    final Iridium app = this.track(Iridium.builder().banner(false).shutdownHook(false).build());

    try (MockedStatic<BeanPool> pool = mockStatic(BeanPool.class)) {
      pool.when(BeanPool::instance).thenReturn(realPool);
      pool.when(BeanPool::initialize).thenAnswer(invocation -> {
        if (initCount.incrementAndGet() >= 2) {
          realPool.put("eventBus", secondBus);
        }
        return null;
      });

      app.start();
      assertTrue(firstBus.publish(new WorkerPing()).isOk());
      assertTrue(firstDelivered.await(5, TimeUnit.SECONDS));
      assertTrue(firstBus.awaitIdle(Duration.ofSeconds(5)));
      assertFalse(firstWorkers.isEmpty());

      app.reload();

      assertTrue(firstBus.publish(new WorkerPing()).isErr());
      for (final Thread worker : firstWorkers) {
        assertTrue(worker.getName().startsWith("iridium-event-"));
        assertFalse(worker.isAlive(), "Expected previous EventBus worker thread to terminate on reload");
      }

      assertTrue(secondBus.publish(new WorkerPing()).isOk());
      assertTrue(secondDelivered.await(5, TimeUnit.SECONDS));

      app.stop();
      assertTrue(secondBus.publish(new WorkerPing()).isErr());
    } finally {
      firstBus.stop();
      secondBus.stop();
    }
  }

  @Test
  void onFatalErrorStopsRunningLifecyclesAndReleasesAwaitShutdown() throws Exception {
    final List<String> order = new CopyOnWriteArrayList<>();
    final CountDownLatch started = new CountDownLatch(1);
    final BeanPool realPool = BeanPool.instance();
    realPool.put("keeper", new LatchLifecycle("keeper", started, order));

    final Iridium app = this.track(new Iridium());
    final Thread runner = new Thread(() -> this.withMockedRuntime(realPool, app::run));
    runner.start();

    assertTrue(started.await(5, TimeUnit.SECONDS));
    assertSame(app, realPool.find(FatalErrorHandler.class).orElseThrow());

    app.onFatalError(new OutOfMemoryError("simulated OOM"));

    runner.join(2_000L);
    assertFalse(runner.isAlive());
    assertEquals(List.of("start:keeper", "stop:keeper"), order);
  }

  @Test
  void startRejectsIncompatibleBeanNamedIridium() {
    final BeanPool realPool = BeanPool.instance();
    realPool.put("iridium", "not-an-iridium-instance");

    final Iridium app = this.track(Iridium.builder().banner(false).shutdownHook(false).build());
    this.withMockedPoolOnly(realPool, () -> assertThrows(IllegalStateException.class, app::start));
  }

  @Test
  void beanPoolLifecycleOverridesServiceLoaderProviderOfSameClass() {
    final BeanPool realPool = BeanPool.instance();
    final EventBusLifecycle custom = new EventBusLifecycle();
    realPool.put("eventBusLifecycle", custom);

    final List<ApplicationLifecycle> discovered = this.track(new Iridium()).discoverLifecycles();
    final long count = discovered.stream()
      .filter(EventBusLifecycle.class::isInstance)
      .count();

    assertEquals(1, count);
    assertTrue(discovered.contains(custom));
  }

  @Test
  void builderSuppressesBannerSkipsShutdownHookCustomizesBeansAndClearsOnStop() {
    final BeanPool realPool = BeanPool.instance();
    final List<String> order = new ArrayList<>();
    realPool.put("svc", new RecordingLifecycle("svc", 0, order));

    final Iridium app = this.track(Iridium.builder()
      .args("--env=test")
      .banner(false)
      .shutdownHook(false)
      .customizeBeans(pool -> pool.put("custom", "injected"))
      .clearBeansOnStop(true)
      .build());

    try (MockedStatic<Banner> banner = mockStatic(Banner.class);
         MockedStatic<BeanPool> pool = mockStatic(BeanPool.class)) {
      pool.when(BeanPool::instance).thenReturn(realPool);
      pool.when(() -> BeanPool.initialize(org.mockito.ArgumentMatchers.any()))
        .thenAnswer(invocation -> {
          final java.util.function.Consumer<BeanPool> customizer = invocation.getArgument(0);
          customizer.accept(realPool);
          return null;
        });

      app.start();
      assertEquals("injected", realPool.get("custom"));
      assertEquals(List.of("start:svc"), order);
      banner.verifyNoInteractions();

      app.stop();
      assertEquals(List.of("start:svc", "stop:svc"), order);
      assertTrue(realPool.find(Iridium.class).isEmpty());
    }
  }

  @Test
  void reloadReinitializesBeanPoolAndReloadsLifecyclesInOrder() {
    final List<String> order = new ArrayList<>();
    final BeanPool realPool = BeanPool.instance();
    realPool.put("second", new RecordingLifecycle("second", 20, order));
    realPool.put("first", new RecordingLifecycle("first", -20, order));

    final Iridium app = this.track(new Iridium());
    this.withMockedPool(realPool, () -> {
      app.reload();
      assertSame(app, realPool.find(Iridium.class).orElseThrow());
    });

    assertEquals(List.of("reload:first", "reload:second"), order);
  }

  @Test
  void reloadUsesActiveLifecyclesWhenRunning() {
    final List<String> order = new ArrayList<>();
    final AtomicBoolean reloaded = new AtomicBoolean();
    final BeanPool realPool = BeanPool.instance();
    realPool.put("svc", new ReloadTrackingLifecycle(order, reloaded));

    final Iridium app = this.track(new Iridium());
    this.withMockedRuntime(realPool, () -> {
      app.start();
      realPool.clear();
      app.reload();
      assertSame(app, realPool.find(Iridium.class).orElseThrow());
    });

    assertTrue(reloaded.get());
    assertEquals(List.of("start", "reload"), order);
  }

  @Test
  void reloadRestoresBeanPoolWhenLifecycleReloadFails() {
    final IllegalStateException boom = new IllegalStateException("reload failed");
    final BeanPool realPool = BeanPool.instance();
    realPool.put("existing", "value");

    final Iridium app = this.track(new Iridium());
    this.withMockedRuntime(realPool, () -> {
      realPool.put("failing", new FailingReloadLifecycle(boom));
      app.start();
      realPool.put("existing", "value");

      final IllegalStateException thrown = assertThrows(IllegalStateException.class, app::reload);
      assertSame(boom, thrown);
      assertEquals("value", realPool.get("existing"));
      assertSame(app, realPool.find(Iridium.class).orElseThrow());
    });
  }

  private void withMockedRuntime(final BeanPool realPool, final Runnable action) {
    try (MockedStatic<Banner> banner = mockStatic(Banner.class);
         MockedStatic<BeanPool> pool = mockStatic(BeanPool.class)) {
      pool.when(BeanPool::instance).thenReturn(realPool);
      action.run();
      banner.verify(Banner::print);
    }
  }

  private void withMockedPool(final BeanPool realPool, final Runnable action) {
    try (MockedStatic<BeanPool> pool = mockStatic(BeanPool.class)) {
      pool.when(BeanPool::instance).thenReturn(realPool);
      action.run();
      pool.verify(BeanPool::initialize);
    }
  }

  private void withMockedPoolOnly(final BeanPool realPool, final Runnable action) {
    try (MockedStatic<BeanPool> pool = mockStatic(BeanPool.class)) {
      pool.when(BeanPool::instance).thenReturn(realPool);
      action.run();
    }
  }

  private Iridium track(final Iridium app) {
    this.apps.add(app);
    return app;
  }

  private record RecordingLifecycle(String name, int priority, List<String> order) implements ApplicationLifecycle {

    @Override
    public void start() {
      this.order.add("start:" + this.name);
    }

    @Override
    public void stop() {
      this.order.add("stop:" + this.name);
    }

    @Override
    public void reload() {
      this.order.add("reload:" + this.name);
    }
  }

  private record LatchLifecycle(String name, CountDownLatch started, List<String> order) implements ApplicationLifecycle {

    @Override
    public void start() {
      this.order.add("start:" + this.name);
      this.started.countDown();
    }

    @Override
    public void stop() {
      this.order.add("stop:" + this.name);
    }

    @Override
    public boolean keepAlive() {
      return true;
    }
  }

  private record FailingLifecycle(int priority, RuntimeException failure, List<String> order) implements ApplicationLifecycle {

    @Override
    public void start() {
      this.order.add("start:failing");
      throw this.failure;
    }
  }

  private record ThrowableFailingLifecycle(int priority, Throwable failure, List<String> order) implements ApplicationLifecycle {

    @Override
    public void start() {
      this.order.add("start:failing");
      this.<RuntimeException>sneakyThrow(this.failure);
    }

    @SuppressWarnings("unchecked")
    private <T extends Throwable> void sneakyThrow(final Throwable thrown) throws T {
      throw (T) thrown;
    }
  }

  private record FailingStopLifecycle(
    String name,
    int priority,
    RuntimeException stopFailure,
    List<String> order
  ) implements ApplicationLifecycle {

    @Override
    public void start() {
      this.order.add("start:" + this.name);
    }

    @Override
    public void stop() {
      this.order.add("stop:" + this.name);
      throw this.stopFailure;
    }
  }

  private record BlockingStartLifecycle(
    String name,
    int priority,
    CountDownLatch entered,
    CountDownLatch release,
    List<String> order
  ) implements ApplicationLifecycle {

    @Override
    public void start() {
      this.order.add("start:" + this.name);
      this.entered.countDown();
      try {
        this.release.await(5, TimeUnit.SECONDS);
      } catch (final InterruptedException interrupted) {
        Thread.currentThread().interrupt();
      }
    }

    @Override
    public void stop() {
      this.order.add("stop:" + this.name);
    }
  }

  private record ReloadTrackingLifecycle(List<String> order, AtomicBoolean reloaded) implements ApplicationLifecycle {

    @Override
    public void start() {
      this.order.add("start");
    }

    @Override
    public void reload() {
      this.reloaded.set(true);
      this.order.add("reload");
    }
  }

  private record FailingReloadLifecycle(RuntimeException failure) implements ApplicationLifecycle {

    @Override
    public void reload() {
      BeanPool.instance().clear();
      throw this.failure;
    }
  }

  private record WorkerPing() {
  }
}
