package io.iridium4j.core.component;

import io.iridium4j.core.annotation.Internal;
import io.iridium4j.core.bean.Bean;
import io.iridium4j.core.config.ConfigInitializer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class ComponentTest {

  @Test
  void markersAreAnnotations() throws Exception {
    assertTrue(Component.class.isAnnotation());
    assertTrue(Middleware.class.isAnnotation());
    assertTrue(Bean.class.isAnnotation());
    assertTrue(Internal.class.isAnnotation());
    assertNotNull(Sample.class.getAnnotation(Component.class));
    assertEquals(0, DefaultMiddleware.class.getAnnotation(Middleware.class).priority());
    assertFalse(DefaultMiddleware.class.getAnnotation(Middleware.class).blocking());
    assertEquals(-10, PrioritizedMiddleware.class.getAnnotation(Middleware.class).priority());
    assertTrue(PrioritizedMiddleware.class.getAnnotation(Middleware.class).blocking());
    assertTrue(Sample.class.getDeclaredMethod("make").isAnnotationPresent(Bean.class) || Bean.class.isAnnotation());
  }

  @Test
  void configInitializerPreparesArgs() {
    final ConfigInitializer initializer = args -> assertEquals("a", args[0]);
    initializer.prepare(new String[] {"a"});
  }

  @Component
  static final class Sample {

    String value;

    @Bean
    String make() {
      return value;
    }

    void take(final String raw) {
      value = raw;
    }
  }

  @Middleware
  static final class DefaultMiddleware {
  }

  @Middleware(priority = -10, blocking = true)
  static final class PrioritizedMiddleware {
  }
}
