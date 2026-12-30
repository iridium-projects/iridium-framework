package io.iridium4j.validation.annotation;

import io.iridium4j.validation.ConstraintValidator;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Meta-annotation marking an annotation as a validation constraint.
 *
 * <p>Custom constraints may declare one or more {@link ConstraintValidator}
 * implementations via {@link #validatedBy()} or compose existing constraints
 * via meta-annotations.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.ANNOTATION_TYPE)
public @interface Constraint {

  /**
   * Optional custom {@link ConstraintValidator} classes validating fields
   * annotated with the declaring constraint annotation.
   *
   * @return custom validator classes
   */
  Class<? extends ConstraintValidator<?, ?>>[] validatedBy() default {};
}
