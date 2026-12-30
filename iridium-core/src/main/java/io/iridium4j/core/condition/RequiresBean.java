package io.iridium4j.core.condition;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Activates a bean or factory method only when every specified bean type is
 * present and active in the {@link io.iridium4j.core.bean.BeanPool}.
 */
@Documented
@Target({ ElementType.TYPE, ElementType.METHOD, ElementType.ANNOTATION_TYPE })
@Retention(RetentionPolicy.RUNTIME)
public @interface RequiresBean {

  /**
   * Required bean types that must be active in the pool.
   *
   * @return required bean types
   */
  Class<?>[] value();
}
