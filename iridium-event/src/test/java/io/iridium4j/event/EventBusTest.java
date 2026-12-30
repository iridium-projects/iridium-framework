package io.iridium4j.event;

import io.iridium4j.core.result.Result;
import io.iridium4j.core.result.Unit;
import io.iridium4j.event.exception.QueueOverflowException;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class EventBusTest {

  @Test
  void rejectsInvalidQueueSlotsEagerly() {
    assertThrows(IllegalArgumentException.class, () -> new EventBus(0, 1));
    assertThrows(IllegalArgumentException.class, () -> new EventBus(1, 1));
    assertThrows(IllegalArgumentException.class, () -> new EventBus(3, 1));
    assertThrows(IllegalArgumentException.class, () -> new EventBus(100, 1));
    assertThrows(IllegalArgumentException.class, () -> new EventBus(-4, 1));
  }

  @Test
  void publishSyncMergesDefinitionsAndRunsInPriorityOrder() {
    final EventBus bus = new EventBus(64, 1);
    final List<String> order = new ArrayList<>();

    bus.register(EventDefinition.of(
      0,
      ShutdownEvent.class,
      EventHandler.of(1000, event -> order.add("last")),
      event -> order.add("default-a")
    ));

    bus.register(EventDefinition.of(
      0,
      ShutdownEvent.class,
      EventHandler.of(-10, event -> order.add("first")),
      event -> order.add("default-b")
    ));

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

  @Test
  void syncModeAndListenersWorkForSyncAndAsyncDispatch() {
    final EventBus bus = new EventBus(64, 1);
    final List<Object> observed = new CopyOnWriteArrayList<>();
    final List<String> order = new ArrayList<>();
    final Consumer<Object> listener = observed::add;

    bus.addListener(listener);
    bus.register(EventDefinition.of(0, StartupEvent.class, event -> order.add("handled")));
    bus.syncMode(true);
    assertTrue(bus.isSyncMode());

    assertTrue(bus.publish(new StartupEvent()).isOk());
    assertEquals(List.of("handled"), order);
    assertEquals(1, observed.size());

    bus.syncMode(false);
    assertTrue(bus.publish(new StartupEvent()).isOk());
    assertTrue(bus.awaitIdle(Duration.ofSeconds(5)));
    assertEquals(2, observed.size());

    bus.removeListener(listener);
    assertTrue(bus.publishSync(new StartupEvent()).isOk());
    assertEquals(2, observed.size());

    bus.stop();
  }

  @Test
  void singleWorkerDeliversAllEventsFromEightThreads() throws Exception {
    final int threads = 8;
    final int perThread = 50;
    final int total = threads * perThread;
    final EventBus bus = new EventBus(1024, 1);
    final CountDownLatch delivered = new CountDownLatch(total);
    final AtomicInteger count = new AtomicInteger();
    final EventDefinition<Payload> definition = EventDefinition.of(0, Payload.class, event -> {
      count.incrementAndGet();
      delivered.countDown();
    });
    bus.register(definition);

    final CyclicBarrier start = new CyclicBarrier(threads);
    final AtomicReference<Throwable> failure = new AtomicReference<>();
    final List<Thread> publishers = new ArrayList<>(threads);
    for (int t = 0; t < threads; t++) {
      final int threadId = t;
      final Thread publisher = new Thread(() -> {
        try {
          start.await(5, TimeUnit.SECONDS);
          for (int i = 0; i < perThread; i++) {
            final Result<Unit, QueueOverflowException> outcome = bus.publish(definition, new Payload(threadId * perThread + i));
            if (outcome.isErr()) {
              failure.compareAndSet(null, new AssertionError("Unexpected overflow for single-worker test"));
              return;
            }
          }
        } catch (final Throwable caught) {
          failure.compareAndSet(null, caught);
        }
      });
      publishers.add(publisher);
      publisher.start();
    }

    for (final Thread publisher : publishers) {
      publisher.join(5_000L);
    }

    try {
      assertNull(failure.get());
      assertTrue(delivered.await(5, TimeUnit.SECONDS));
      assertEquals(total, count.get());
    } finally {
      bus.stop();
    }
  }

  @Test
  void thirtyTwoConcurrentPublishersTenThousandEventsEachLoseZeroAcceptedEvents() throws Exception {
    final int threads = 32;
    final int perThread = 10_000;
    final int total = threads * perThread;
    final EventBus bus = new EventBus(16_384, 4);
    final AtomicInteger delivered = new AtomicInteger();
    final AtomicInteger accepted = new AtomicInteger();
    final EventDefinition<Payload> definition = EventDefinition.of(0, Payload.class, event -> delivered.incrementAndGet());
    bus.register(definition);

    final CyclicBarrier start = new CyclicBarrier(threads);
    final AtomicReference<Throwable> failure = new AtomicReference<>();
    final List<Thread> publishers = new ArrayList<>(threads);
    for (int t = 0; t < threads; t++) {
      final Thread publisher = new Thread(() -> {
        try {
          start.await(5, TimeUnit.SECONDS);
          final Payload payload = new Payload(1);
          for (int i = 0; i < perThread; i++) {
            while (bus.publish(definition, payload).isErr()) {
              Thread.onSpinWait();
            }
            accepted.incrementAndGet();
          }
        } catch (final Throwable caught) {
          failure.compareAndSet(null, caught);
        }
      });
      publishers.add(publisher);
      publisher.start();
    }

    for (final Thread publisher : publishers) {
      publisher.join(20_000L);
    }

    try {
      assertNull(failure.get());
      assertEquals(total, accepted.get());
      assertTrue(bus.awaitIdle(Duration.ofSeconds(15)));
      assertEquals(total, delivered.get());

      // Verify queue health after contention burst: 100 subsequent single-threaded publishes succeed and deliver
      final int followUp = 100;
      for (int i = 0; i < followUp; i++) {
        assertTrue(bus.publish(definition, new Payload(i)).isOk());
      }
      assertTrue(bus.awaitIdle(Duration.ofSeconds(5)));
      assertEquals(total + followUp, delivered.get());
    } finally {
      bus.stop();
    }
  }

  @Test
  void workersSurviveStackOverflowAssertionErrorAndCheckedThrowables() throws Exception {
    final EventBus bus = new EventBus(256, 4);
    final CountDownLatch badSeen = new CountDownLatch(8);
    final EventDefinition<BadEvent> badDef = EventDefinition.of(0, BadEvent.class, event -> {
      badSeen.countDown();
      switch (event.kind()) {
        case 0 -> throw new StackOverflowError("simulated stack overflow");
        case 1 -> throw new AssertionError("simulated assertion error");
        case 2 -> this.<RuntimeException>sneakyThrow(new IOException("simulated checked throwable"));
        default -> throw new IllegalStateException("simulated runtime exception");
      }
    });
    final EventDefinition<DirectThrowEvent> directDef = new EventDefinition<>() {
      @Override
      public int id() {
        return 1;
      }

      @Override
      public Class<DirectThrowEvent> type() {
        return DirectThrowEvent.class;
      }

      @Override
      @SuppressWarnings("unchecked")
      public EventHandler<DirectThrowEvent>[] handlers() {
        return new EventHandler[0];
      }

      @Override
      public void dispatch(final DirectThrowEvent event) {
        badSeen.countDown();
        if (event.checked()) {
          EventBusTest.this.<RuntimeException>sneakyThrow(new IOException("direct checked failure"));
        }
        throw new StackOverflowError("direct stack overflow");
      }
    };

    final CountDownLatch goodDelivered = new CountDownLatch(100);
    final EventDefinition<Payload> goodDef = EventDefinition.of(2, Payload.class, event -> goodDelivered.countDown());
    bus.register(badDef);
    bus.register(directDef);
    bus.register(goodDef);

    try {
      assertTrue(bus.publish(new BadEvent(0)).isOk());
      assertTrue(bus.publish(new BadEvent(1)).isOk());
      assertTrue(bus.publish(new BadEvent(2)).isOk());
      assertTrue(bus.publish(new BadEvent(3)).isOk());
      assertTrue(bus.publish(new BadEvent(0)).isOk());
      assertTrue(bus.publish(new BadEvent(1)).isOk());
      assertTrue(bus.publish(new DirectThrowEvent(false)).isOk());
      assertTrue(bus.publish(new DirectThrowEvent(true)).isOk());

      assertTrue(badSeen.await(5, TimeUnit.SECONDS));

      for (int i = 0; i < 100; i++) {
        assertTrue(bus.publish(new Payload(i)).isOk());
      }
      assertTrue(goodDelivered.await(5, TimeUnit.SECONDS));
    } finally {
      bus.stop();
    }
  }

  @Test
  void failingListenerDoesNotHideEventFromSiblingListenersOrObservers() throws Exception {
    final EventBus bus = new EventBus(64, 1);
    final List<String> syncSeen = new CopyOnWriteArrayList<>();
    final List<String> observerSeen = new CopyOnWriteArrayList<>();
    final CountDownLatch asyncDone = new CountDownLatch(2);

    bus.addListener(event -> {
      throw new AssertionError("observer boom");
    });
    bus.addListener(event -> {
      observerSeen.add(event.getClass().getSimpleName());
      if (event instanceof final Payload payload && payload.value() == 2) {
        asyncDone.countDown();
      }
    });

    bus.register(EventDefinition.of(
      0,
      Payload.class,
      EventHandler.of(-10, event -> syncSeen.add("before-" + event.value())),
      EventHandler.of(0, event -> {
        throw new IllegalStateException("handler boom");
      }),
      EventHandler.of(5, event -> {
        throw new AssertionError("handler error");
      }),
      EventHandler.of(10, event -> {
        syncSeen.add("after-" + event.value());
        if (event.value() == 2) {
          asyncDone.countDown();
        }
      })
    ));

    try {
      assertTrue(bus.publishSync(new Payload(1)).isOk());
      assertEquals(List.of("before-1", "after-1"), syncSeen);
      assertEquals(List.of("Payload"), observerSeen);

      assertTrue(bus.publish(new Payload(2)).isOk());
      assertTrue(asyncDone.await(5, TimeUnit.SECONDS));
      assertEquals(List.of("before-1", "after-1", "before-2", "after-2"), syncSeen);
      assertEquals(List.of("Payload", "Payload"), observerSeen);
    } finally {
      bus.stop();
    }
  }

  @Test
  void stopWithTimeoutInterruptsStuckWorkerAndDrainsRemainingQueue() throws Exception {
    final EventBus bus = new EventBus(64, 1);
    final CountDownLatch workerStuck = new CountDownLatch(1);
    final CountDownLatch neverReleased = new CountDownLatch(1);
    final AtomicBoolean interrupted = new AtomicBoolean(false);
    final List<Integer> drained = new CopyOnWriteArrayList<>();

    bus.register(EventDefinition.of(0, BlockEvent.class, event -> {
      workerStuck.countDown();
      try {
        neverReleased.await();
      } catch (final InterruptedException caught) {
        interrupted.set(true);
        Thread.currentThread().interrupt();
      }
    }));
    bus.register(EventDefinition.of(1, Payload.class, event -> drained.add(event.value())));

    assertTrue(bus.publish(new BlockEvent()).isOk());
    assertTrue(workerStuck.await(5, TimeUnit.SECONDS));

    for (int i = 1; i <= 5; i++) {
      assertTrue(bus.publish(new Payload(i)).isOk());
    }

    final long startNanos = System.nanoTime();
    bus.stop(Duration.ofMillis(100));
    final long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);

    assertTrue(elapsedMs < 3_000L, "Expected bounded shutdown but took " + elapsedMs + " ms");
    assertTrue(interrupted.get(), "Expected stuck worker to be interrupted");
    assertEquals(List.of(1, 2, 3, 4, 5), drained);
    assertTrue(bus.publish(new Payload(6)).isErr());

    // Second stop call is idempotent
    bus.stop(Duration.ofMillis(50));
  }

  @Test
  void shutdownDrainContinuesPastThrowingEvent() throws Exception {
    final EventBus bus = new EventBus(64, 1);
    final CountDownLatch workerStuck = new CountDownLatch(1);
    final CountDownLatch neverReleased = new CountDownLatch(1);
    final List<Integer> delivered = new CopyOnWriteArrayList<>();

    bus.register(EventDefinition.of(0, BlockEvent.class, event -> {
      workerStuck.countDown();
      try {
        neverReleased.await();
      } catch (final InterruptedException caught) {
        Thread.currentThread().interrupt();
      }
    }));

    final EventDefinition<Payload> payloadDef = EventDefinition.of(1, Payload.class, event -> delivered.add(event.value()));
    final EventDefinition<DirectThrowEvent> throwingDef = new EventDefinition<>() {
      @Override
      public int id() {
        return 2;
      }

      @Override
      public Class<DirectThrowEvent> type() {
        return DirectThrowEvent.class;
      }

      @Override
      @SuppressWarnings("unchecked")
      public EventHandler<DirectThrowEvent>[] handlers() {
        return new EventHandler[0];
      }

      @Override
      public void dispatch(final DirectThrowEvent event) {
        throw new AssertionError("drain failure");
      }
    };
    bus.register(payloadDef);
    bus.register(throwingDef);

    assertTrue(bus.publish(new BlockEvent()).isOk());
    assertTrue(workerStuck.await(5, TimeUnit.SECONDS));

    assertTrue(bus.publish(new Payload(1)).isOk());
    assertTrue(bus.publish(new DirectThrowEvent(false)).isOk());
    assertTrue(bus.publish(new Payload(2)).isOk());
    assertTrue(bus.publish(new Payload(3)).isOk());

    bus.stop(Duration.ofMillis(50));

    assertEquals(List.of(1, 2, 3), delivered);
  }

  @Test
  void racingPublishesAndStopNeverLoseAcceptedEvents() throws Exception {
    final int rounds = 20;
    final int publisherCount = 8;

    for (int round = 0; round < rounds; round++) {
      final EventBus bus = new EventBus(4096, 2);
      final AtomicInteger accepted = new AtomicInteger();
      final AtomicInteger delivered = new AtomicInteger();
      final EventDefinition<Payload> definition = EventDefinition.of(0, Payload.class, event -> delivered.incrementAndGet());
      bus.register(definition);

      final CountDownLatch publishersReady = new CountDownLatch(publisherCount);
      final AtomicBoolean keepPublishing = new AtomicBoolean(true);
      final List<Thread> publishers = new ArrayList<>(publisherCount);
      for (int p = 0; p < publisherCount; p++) {
        final Thread thread = new Thread(() -> {
          publishersReady.countDown();
          final Payload payload = new Payload(1);
          while (keepPublishing.get()) {
            if (bus.publish(definition, payload).isOk()) {
              accepted.incrementAndGet();
            }
          }
        });
        publishers.add(thread);
        thread.start();
      }

      assertTrue(publishersReady.await(5, TimeUnit.SECONDS));
      LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(3));
      bus.stop();
      keepPublishing.set(false);

      for (final Thread thread : publishers) {
        thread.join(5_000L);
      }

      assertEquals(accepted.get(), delivered.get(), "Lost accepted events on round " + round);
    }
  }

  @Test
  void singleEventParkBoundaryWakeupStress() throws Exception {
    final EventBus bus = new EventBus(64, 2);
    final AtomicReference<CountDownLatch> current = new AtomicReference<>();
    final EventDefinition<Payload> definition = EventDefinition.of(0, Payload.class, event -> current.get().countDown());
    bus.register(definition);

    try {
      for (int i = 0; i < 500; i++) {
        final CountDownLatch latch = new CountDownLatch(1);
        current.set(latch);
        assertTrue(bus.publish(definition, new Payload(i)).isOk());
        assertTrue(latch.await(2, TimeUnit.SECONDS), "Stuck wakeup at iteration " + i);
        if ((i & 3) == 0) {
          LockSupport.parkNanos(50_000L);
        }
      }
    } finally {
      bus.stop();
    }
  }

  @Test
  void simultaneousFirstPublishesWithSixteenThreadsNeverFail() throws Exception {
    final int threads = 16;

    for (int round = 0; round < 25; round++) {
      final EventBus bus = new EventBus(256, 4);
      final CountDownLatch delivered = new CountDownLatch(threads);
      final EventDefinition<Payload> definition = EventDefinition.of(0, Payload.class, event -> delivered.countDown());
      bus.register(definition);

      final CyclicBarrier barrier = new CyclicBarrier(threads);
      final AtomicReference<Throwable> failure = new AtomicReference<>();
      final List<Thread> publishers = new ArrayList<>(threads);
      for (int t = 0; t < threads; t++) {
        final int id = t;
        final Thread thread = new Thread(() -> {
          try {
            barrier.await(5, TimeUnit.SECONDS);
            final Result<Unit, Exception> result = bus.publish(new Payload(id));
            if (result.isErr()) {
              failure.compareAndSet(null, new AssertionError("First publish failed: " + result));
            }
          } catch (final Throwable caught) {
            failure.compareAndSet(null, caught);
          }
        });
        publishers.add(thread);
        thread.start();
      }

      for (final Thread thread : publishers) {
        thread.join(5_000L);
      }

      try {
        assertNull(failure.get(), "Failed on round " + round);
        assertTrue(delivered.await(5, TimeUnit.SECONDS), "Undelivered events on round " + round);
      } finally {
        bus.stop();
      }
    }
  }

  @Test
  void wakesIdleWorkersFourThroughSevenWhileFirstFourAreBlocked() throws Exception {
    final EventBus bus = new EventBus(64, 8);
    final CountDownLatch fourBlocked = new CountDownLatch(4);
    final CountDownLatch releaseBlocked = new CountDownLatch(1);
    final Set<String> blockedThreads = ConcurrentHashMap.newKeySet();
    final Set<String> fastThreads = ConcurrentHashMap.newKeySet();
    final CountDownLatch fastDone = new CountDownLatch(20);

    bus.register(EventDefinition.of(0, BlockEvent.class, event -> {
      blockedThreads.add(Thread.currentThread().getName());
      fourBlocked.countDown();
      try {
        releaseBlocked.await(10, TimeUnit.SECONDS);
      } catch (final InterruptedException interrupted) {
        Thread.currentThread().interrupt();
      }
    }));

    bus.register(EventDefinition.of(1, Payload.class, event -> {
      fastThreads.add(Thread.currentThread().getName());
      fastDone.countDown();
    }));

    try {
      for (int i = 0; i < 4; i++) {
        assertTrue(bus.publish(new BlockEvent()).isOk());
      }
      assertTrue(fourBlocked.await(5, TimeUnit.SECONDS));

      // Let idle workers 4..7 settle into their parked state
      LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(25));

      for (int i = 0; i < 20; i++) {
        assertTrue(bus.publish(new Payload(i)).isOk());
      }

      assertTrue(
        fastDone.await(5, TimeUnit.SECONDS),
        "Idle workers 4..7 should have processed fast events while 4 workers were blocked"
      );
      assertTrue(
        fastThreads.stream().anyMatch(name -> !blockedThreads.contains(name)),
        "Expected events to run on unblocked workers beyond the first four"
      );
    } finally {
      releaseBlocked.countDown();
      bus.stop();
    }
  }

  @SuppressWarnings("unchecked")
  private <T extends Throwable> void sneakyThrow(final Throwable failure) throws T {
    throw (T) failure;
  }

  private record Payload(int value) {
  }

  private record BadEvent(int kind) {
  }

  private record DirectThrowEvent(boolean checked) {
  }

  private record BlockEvent() {
  }
}
