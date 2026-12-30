package io.iridium4j.event;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a method as an event subscriber. The method must be a public instance
 * method that takes a single {@code @Event} parameter and returns {@code void}.
 */
@Target({ ElementType.METHOD, ElementType.ANNOTATION_TYPE })
@Retention(RetentionPolicy.CLASS)
public @interface Subscribe {

  /**
   * Execution priority for this handler. Lower values run first.
   *
   * @return the handler priority, defaulting to {@code 0}
   */
  int priority() default 0;
}
