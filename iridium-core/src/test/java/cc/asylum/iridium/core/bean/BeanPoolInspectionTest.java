package cc.asylum.iridium.core.bean;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class BeanPoolInspectionTest {

  interface Service {
  }

  static final class AlphaService implements Service {
  }

  static final class BetaService implements Service {
  }

  @Test
  void createReturnsIsolatedPoolAndDefinitionsDoNotInstantiateLazyFactories() {
    final AtomicBoolean constructed = new AtomicBoolean(false);
    final BeanPool pool = BeanPool.create();
    assertNotSame(BeanPool.instance(), pool);

    pool.register("alpha", AlphaService.class, () -> {
      constructed.set(true);
      return new AlphaService();
    });
    pool.put("beta", new BetaService());
    pool.onReady(() -> {
    });

    final List<BeanDefinition> all = pool.definitions();
    assertEquals(2, all.size());
    assertFalse(constructed.get());
    assertFalse(all.get(0).instantiated());
    assertEquals(AlphaService.class, all.get(0).type());
    assertTrue(all.get(0).isAssignableTo(Service.class));
    assertTrue(all.get(1).instantiated());
    assertEquals(1, pool.readyHookCount());

    final Optional<BeanDefinition> found = pool.findDefinition(AlphaService.class);
    assertTrue(found.isPresent());
    assertEquals("alpha", found.get().name());
    assertFalse(constructed.get());

    assertEquals(2, pool.allDefinitions(Service.class).size());
    assertThrows(IllegalStateException.class, () -> pool.findDefinition(Service.class));
  }
}
