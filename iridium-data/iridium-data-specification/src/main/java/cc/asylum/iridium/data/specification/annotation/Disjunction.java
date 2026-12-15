package cc.asylum.iridium.data.specification.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Combines nested {@link And} groups (and optional standalone {@link Spec}
 * predicates) with logical OR: {@code (and_1) OR (and_2) OR spec_1 ...}.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({
  ElementType.PARAMETER,
  ElementType.TYPE
})
public @interface Disjunction {

  /**
   * Returns the {@link And} groups to join with logical OR.
   *
   * @return the conjunctive groups
   */
  And[] value();

  /**
   * Returns additional standalone {@link Spec} predicates joined with logical OR.
   *
   * @return the additional OR predicates
   */
  Spec[] or() default {};
}
