package io.iridium4j.core.bean;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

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
}
