package io.iridium4j.event.test;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Configures {@link io.iridium4j.event.EventBus} behavior for tests running
 * with an {@link io.iridium4j.core.context.ApplicationContext}.
 */
@Target({ ElementType.TYPE, ElementType.METHOD })
@Retention(RetentionPolicy.RUNTIME)
public @interface EventTest {

  /**
   * When {@code true} (the default), routes asynchronous
   * {@link io.iridium4j.event.EventBus#publish(Object)} calls synchronously on
   * the caller thread for deterministic assertions.
   *
   * @return {@code true} to enable synchronous dispatch mode
   */
  boolean sync() default true;
}
