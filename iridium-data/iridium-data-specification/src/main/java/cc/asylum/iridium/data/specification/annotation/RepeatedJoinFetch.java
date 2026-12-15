package cc.asylum.iridium.data.specification.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Container for repeated {@link JoinFetch} annotations.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({
  ElementType.PARAMETER,
  ElementType.TYPE
})
public @interface RepeatedJoinFetch {

  /**
   * Returns the declared {@link JoinFetch} annotations in declaration order.
   *
   * @return the repeated fetch joins
   */
  JoinFetch[] value() default {};
}
