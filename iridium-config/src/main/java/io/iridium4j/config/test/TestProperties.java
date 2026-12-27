package io.iridium4j.config.test;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Container annotation for repeatable {@link TestProperty} declarations.
 */
@Target({ ElementType.TYPE, ElementType.METHOD })
@Retention(RetentionPolicy.RUNTIME)
public @interface TestProperties {

  /**
   * Returns the declared property overrides.
   *
   * @return the property overrides
   */
  TestProperty[] value();
}
