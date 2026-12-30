package io.iridium4j.validation.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Requires the annotated string, array, or collection to have a size within the
 * given bounds.
 */
@Constraint
@Retention(RetentionPolicy.RUNTIME)
@Target({ ElementType.FIELD, ElementType.ANNOTATION_TYPE })
public @interface Size {

  /**
   * Returns the inclusive minimum size.
   *
   * @return the minimum size
   */
  int min() default 0;

  /**
   * Returns the inclusive maximum size.
   *
   * @return the maximum size
   */
  int max() default Integer.MAX_VALUE;
}
