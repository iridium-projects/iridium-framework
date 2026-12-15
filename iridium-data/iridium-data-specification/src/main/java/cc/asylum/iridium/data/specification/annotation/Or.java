package cc.asylum.iridium.data.specification.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Combines multiple {@link Spec} predicates with logical OR.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({
  ElementType.PARAMETER,
  ElementType.TYPE
})
public @interface Or {

  /**
   * Returns the predicates combined with logical OR.
   *
   * @return the grouped predicates
   */
  Spec[] value();
}
