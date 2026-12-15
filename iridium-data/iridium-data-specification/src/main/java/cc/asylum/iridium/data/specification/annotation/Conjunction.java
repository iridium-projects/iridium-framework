package cc.asylum.iridium.data.specification.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Combines nested {@link Or} groups (and optional standalone {@link Spec}
 * predicates) with logical AND: {@code (or_1) AND (or_2) AND spec_1 ...}.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({
  ElementType.PARAMETER,
  ElementType.TYPE
})
public @interface Conjunction {

  /**
   * Returns the {@link Or} groups to join with logical AND.
   *
   * @return the disjunctive groups
   */
  Or[] value();

  /**
   * Returns additional standalone {@link Spec} predicates joined with logical AND.
   *
   * @return the additional AND predicates
   */
  Spec[] and() default {};
}
