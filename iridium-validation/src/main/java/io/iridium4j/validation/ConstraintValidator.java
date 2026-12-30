package io.iridium4j.validation;

import io.iridium4j.core.annotation.Spi;

import java.lang.annotation.Annotation;

/**
 * SPI for custom validation constraints referenced via
 * {@link io.iridium4j.validation.annotation.Constraint#validatedBy()}.
 *
 * <p>Implementations may be registered as managed {@code @Component} beans
 * (discovered via {@link io.iridium4j.core.bean.BeanPool}) or provide a public
 * no-argument constructor for stateless instantiation.
 *
 * @param <A> the custom constraint annotation type
 * @param <T> the validated field value type
 */
@Spi
public interface ConstraintValidator<A extends Annotation, T> {

  /**
   * Initializes this validator with the constraint annotation declared on the
   * target field. Called once per field before the first validation.
   *
   * @param constraint the constraint annotation instance
   */
  default void initialize(final A constraint) {
  }

  /**
   * Validates the given field value.
   *
   * @param value the field value to validate (may be {@code null})
   * @return {@code true} if valid, {@code false} to record a violation
   */
  boolean isValid(final T value);
}
