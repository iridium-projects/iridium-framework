package io.iridium4j.validation.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Requires the annotated numeric field to fit within the given number of
 * integer and fraction digits.
 */
@Constraint
@Retention(RetentionPolicy.RUNTIME)
@Target({ ElementType.FIELD, ElementType.ANNOTATION_TYPE })
public @interface Digits {

  /**
   * Returns the maximum number of integer digits.
   *
   * @return the integer digit count
   */
  int integer();

  /**
   * Returns the maximum number of fraction digits.
   *
   * @return the fraction digit count
   */
  int fraction();
}
