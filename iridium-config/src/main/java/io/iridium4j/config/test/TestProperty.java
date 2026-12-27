package io.iridium4j.config.test;

import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares a single configuration property override on a test class or test
 * method. Method-level annotations override class-level ones when the test
 * context is method-scoped.
 */
@Target({ ElementType.TYPE, ElementType.METHOD })
@Retention(RetentionPolicy.RUNTIME)
@Repeatable(TestProperties.class)
public @interface TestProperty {

  /**
   * Returns the configuration key.
   *
   * @return the configuration key
   */
  String key();

  /**
   * Returns the configuration value.
   *
   * @return the configuration value
   */
  String value();
}
