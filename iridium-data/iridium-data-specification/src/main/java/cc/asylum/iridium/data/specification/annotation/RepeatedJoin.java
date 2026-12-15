package cc.asylum.iridium.data.specification.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Container for repeated {@link Join} annotations.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({
  ElementType.PARAMETER,
  ElementType.TYPE
})
public @interface RepeatedJoin {

  /**
   * Returns the declared {@link Join} annotations in declaration order.
   *
   * @return the repeated joins
   */
  Join[] value() default {};
}
