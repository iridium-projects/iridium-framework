package io.iridium4j.validation.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Requires the annotated numeric field to be greater than or equal to
 * {@link #value()}.
 */
@Constraint
@Retention(RetentionPolicy.RUNTIME)
@Target({ ElementType.FIELD, ElementType.ANNOTATION_TYPE })
public @interface Min {

  /**
   * Returns the inclusive minimum.
   *
   * @return the minimum value
   */
  long value();
}
