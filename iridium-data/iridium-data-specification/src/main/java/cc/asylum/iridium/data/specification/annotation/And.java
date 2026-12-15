package cc.asylum.iridium.data.specification.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Combines multiple {@link Spec} predicates with logical AND, and acts as the
 * container for repeated {@link Spec} annotations.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({
  ElementType.PARAMETER,
  ElementType.TYPE
})
public @interface And {

  /**
   * Returns the predicates combined with logical AND.
   *
   * @return the grouped predicates
   */
  Spec[] value();
}
