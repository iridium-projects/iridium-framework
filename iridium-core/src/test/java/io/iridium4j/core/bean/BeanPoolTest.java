package io.iridium4j.core.bean;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
final class BeanPoolTest {

  @AfterEach
  void reset() {
    BeanPool.instance().clear();
  }

  @Test
  void putGetAndClearByName() {
    final BeanPool pool = BeanPool.instance();
    final String bean = "alpha";
    pool.put("alpha", bean);
    assertSame(bean, pool.get("alpha"));
    assertNull(pool.get("missing"));
    pool.clear();
    assertNull(pool.get("alpha"));
  }

  @Test
  void getByTypeCachesAndRejectsMissing() {
    final BeanPool pool = BeanPool.instance();
    final String bean = "only";
    pool.put("only", bean);
    assertSame(bean, pool.get(String.class));
    assertSame(bean, pool.get(String.class));
    assertSame(bean, pool.get(CharSequence.class));
    pool.put("other", 1);
    assertEquals(1, pool.get(Integer.class));
    final IllegalStateException missing = assertThrows(IllegalStateException.class, () -> pool.get(List.class));
    assertTrue(missing.getMessage().contains(List.class.getName()));
  }

  @Test
  void getByTypeRejectsAmbiguous() {
    final BeanPool pool = BeanPool.instance();
    pool.put("a", "one");
    pool.put("b", "two");
    final IllegalStateException failure = assertThrows(IllegalStateException.class, () -> pool.get(String.class));
    assertTrue(failure.getMessage().contains("2"));
    assertThrows(IllegalStateException.class, () -> pool.get(String.class));
  }

  @Test
  void allReturnsMatchingBeans() {
    final BeanPool pool = BeanPool.instance();
    pool.put("a", "one");
    pool.put("b", 2);
    pool.put("c", "three");
    assertEquals(List.of("one", "three"), pool.all(String.class));
    assertEquals(List.of(), pool.all(List.class));
  }

  @Test
  void registrarWritesIntoThePool() {
    final BeanPool pool = BeanPool.instance();
    new SampleBeanRegistrar().register(pool);
    assertEquals("from-service", pool.get("sample"));
  }

  @Test
  void lazyRegistrationResolvesDependenciesRegardlessOfOrder() {
    final BeanPool pool = BeanPool.instance();
    pool.register("consumer", StringBuilder.class, () -> new StringBuilder(pool.get(String.class)));
    pool.register("provider", String.class, () -> "hello");

    assertEquals("hello", pool.get(StringBuilder.class).toString());
    assertEquals("hello", pool.get(String.class));
  }

  @Test
  void findReturnsOptionalAndRejectsAmbiguous() {
    final BeanPool pool = BeanPool.instance();
    assertTrue(pool.find(String.class).isEmpty());

    pool.register("only", String.class, () -> "one");
    assertEquals("one", pool.find(String.class).orElseThrow());

    pool.register("second", String.class, () -> "two");
    assertThrows(IllegalStateException.class, () -> pool.find(String.class));
  }

  @Test
  void allResolvesLazyFactoriesInRegistrationOrder() {
    final BeanPool pool = BeanPool.instance();
    pool.register("first", String.class, () -> "a");
    pool.put("second", "b");
    pool.register("third", String.class, () -> "c");

    assertEquals(List.of("a", "b", "c"), pool.all(String.class));
  }

  @Test
  void detectsCircularBeanDependencies() {
    final BeanPool pool = BeanPool.instance();
    pool.register("a", String.class, () -> pool.get(Integer.class).toString());
    pool.register("b", Integer.class, () -> pool.get(String.class).length());

    final IllegalStateException error = assertThrows(IllegalStateException.class, () -> pool.get(String.class));
    assertTrue(error.getMessage().contains("Circular bean dependency"));
    assertTrue(error.getMessage().contains("a -> b -> a"));
  }

  @Test
  void readyInstantiatesFactoriesAndRunsReadyHooks() {
    final BeanPool pool = BeanPool.instance();
    final StringBuilder log = new StringBuilder();
    pool.onReady(() -> log.append("ready:").append(pool.get(String.class)));
    pool.register("greeting", String.class, () -> {
      log.append("init:");
      return "hi";
    });

    assertEquals("", log.toString());
    pool.ready();
    assertEquals("init:ready:hi", log.toString());
  }

  @Test
  void replaceRemovesMatchingEntriesAndInsertsReplacement() {
    final BeanPool pool = BeanPool.instance();
    pool.register("first", CharSequence.class, () -> "a");
    pool.put("second", new StringBuilder("b"));
    pool.put("other", 42);

    pool.replace(CharSequence.class, "replacement");
    assertEquals("replacement", pool.get(CharSequence.class));
    assertEquals("replacement", pool.get("first"));
    assertNull(pool.get("second"));
    assertEquals(42, pool.get(Integer.class));

    pool.replace(Double.class, 3.5);
    assertEquals(3.5, pool.get(Double.class));
    assertEquals(3.5, pool.get("double"));

    pool.replace(Double.class, "customDouble", 7.5);
    assertEquals(7.5, pool.get(Double.class));
    assertEquals(7.5, pool.get("customDouble"));
    assertNull(pool.get("double"));
  }

  @Test
  void initializeCustomizerRunsBeforeReady() {
    final BeanPool.Snapshot previous = BeanPool.instance().snapshot();
    try {
      BeanPool.initialize(pool -> {
        pool.register("consumer", StringBuilder.class, () -> new StringBuilder("got:" + pool.get(String.class)));
        pool.register("original", String.class, () -> "orig");
        pool.replace(String.class, "fake");
      });

      assertEquals("fake", BeanPool.instance().get(String.class));
      assertEquals("got:fake", BeanPool.instance().get(StringBuilder.class).toString());
    } finally {
      BeanPool.instance().restore(previous);
    }
  }

  @Test
  void snapshotAndRestorePreserveEntriesAndReadyHooks() {
    final BeanPool pool = BeanPool.instance();
    final StringBuilder log = new StringBuilder();
    pool.put("alpha", "one");
    pool.onReady(() -> log.append("hook"));

    final BeanPool.Snapshot snapshot = pool.snapshot();

    pool.clear();
    pool.put("beta", "two");
    assertNull(pool.get("alpha"));
    assertEquals("two", pool.get("beta"));

    pool.restore(snapshot);
    assertEquals("one", pool.get("alpha"));
    assertEquals("one", pool.get(String.class));
    assertNull(pool.get("beta"));
    pool.ready();
    assertEquals("hook", log.toString());
  }

  @Test
  void registerRejectsDuplicateBeanNameWithDetailedMessage() {
    final BeanPool pool = BeanPool.create();
    pool.register("service", String.class, () -> "first");

    final IllegalStateException error = assertThrows(
      IllegalStateException.class,
      () -> pool.register("service", Integer.class, () -> 42)
    );
    assertEquals(
      "Duplicate bean name 'service': cannot register 'java.lang.Integer' because 'java.lang.String' is already registered",
      error.getMessage()
    );
    assertEquals("first", pool.get("service"));
  }

  @Test
  void registerIfAbsentIsIdempotentForSameClassAndRejectsDifferentClass() {
    final BeanPool pool = BeanPool.create();
    final AtomicInteger calls = new AtomicInteger();

    pool.registerIfAbsent("bus", String.class, () -> {
      calls.incrementAndGet();
      return "first";
    });
    pool.registerIfAbsent("bus", String.class, () -> {
      calls.incrementAndGet();
      return "second";
    });

    assertEquals("first", pool.get("bus"));
    assertEquals(1, calls.get());
    assertEquals(2, pool.registeredBeans().size());
    assertTrue(pool.registeredBeans().stream().allMatch(BeanPool.RegisteredBeanInfo::synthetic));

    final IllegalStateException conflict = assertThrows(
      IllegalStateException.class,
      () -> pool.registerIfAbsent("bus", Integer.class, () -> 1)
    );
    assertTrue(conflict.getMessage().contains("Duplicate bean name 'bus'"));
  }

  @Test
  void putBuiltInRejectsIncompatibleExistingBeanAndAllowsCompatibleType() {
    final BeanPool pool = BeanPool.create();
    pool.register("applicationContext", Integer.class, () -> 123);

    assertThrows(IllegalStateException.class, () -> pool.putBuiltIn("applicationContext", "wrong"));

    pool.put("charSeq", "initial");
    pool.putBuiltIn("charSeq", "updated");
    assertEquals("updated", pool.get("charSeq"));
  }

  @Test
  void reinitializeSwapsStateAtomicallyAndKeepsPreviousStateOnFailure() throws Exception {
    final BeanPool pool = BeanPool.create();
    final ClassLoader emptyLoader = new ClassLoader(null) {};

    pool.reinitialize(emptyLoader, staging -> staging.put("version", "v1"));
    assertEquals("v1", pool.get("version"));
    assertEquals("v1", pool.get(String.class));

    assertThrows(IllegalStateException.class, () -> pool.reinitialize(emptyLoader, staging -> {
      staging.put("version", "v2");
      staging.register("broken", Integer.class, () -> {
        throw new IllegalStateException("boom");
      });
    }));
    assertEquals("v1", pool.get("version"));
    assertEquals("v1", pool.get(String.class));

    final AtomicBoolean running = new AtomicBoolean(true);
    final AtomicReference<Throwable> readerFailure = new AtomicReference<>();
    final CountDownLatch started = new CountDownLatch(4);

    try (final ExecutorService executor = Executors.newFixedThreadPool(5)) {
      final List<Future<?>> readers = new ArrayList<>();
      for (int i = 0; i < 4; i++) {
        readers.add(executor.submit(() -> {
          started.countDown();
          while (running.get()) {
            try {
              final String byName = pool.get("version");
              final String byType = pool.find(String.class).orElse(null);
              if (byName == null || byType == null) {
                readerFailure.compareAndSet(null, new AssertionError("Observed missing bean during reload: " + byName + "/" + byType));
                return;
              }
            } catch (final Throwable t) {
              readerFailure.compareAndSet(null, t);
              return;
            }
          }
        }));
      }

      assertTrue(started.await(5, TimeUnit.SECONDS));
      for (int round = 2; round <= 40; round++) {
        final String label = "v" + round;
        pool.reinitialize(emptyLoader, staging -> staging.put("version", label));
      }
      running.set(false);
      for (final Future<?> reader : readers) {
        reader.get(5, TimeUnit.SECONDS);
      }
    }

    assertNull(readerFailure.get(), () -> "Concurrent reader failed: " + readerFailure.get());
    assertEquals("v40", pool.get("version"));
  }

  @Test
  void concurrentFindByTypeIsThreadSafeAndResolvesLazyBeanOnce() throws Exception {
    final BeanPool pool = BeanPool.create();
    final AtomicInteger creations = new AtomicInteger();
    pool.register("only", String.class, () -> {
      creations.incrementAndGet();
      return "shared-value";
    });

    final int threads = 8;
    final CountDownLatch start = new CountDownLatch(1);
    final List<Future<String>> futures = new ArrayList<>();

    try (final ExecutorService executor = Executors.newFixedThreadPool(threads)) {
      for (int i = 0; i < threads; i++) {
        futures.add(executor.submit(() -> {
          start.await(5, TimeUnit.SECONDS);
          String last = null;
          for (int j = 0; j < 200; j++) {
            last = pool.find(String.class).orElseThrow();
          }
          return last;
        }));
      }

      start.countDown();
      for (final Future<String> future : futures) {
        assertEquals("shared-value", future.get(5, TimeUnit.SECONDS));
      }
    }

    assertEquals(1, creations.get());
  }
}
