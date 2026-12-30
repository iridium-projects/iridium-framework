package io.iridium4j.core.condition;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Activates a bean or factory method only when no active non-default bean of
 * any specified type exists in the {@link io.iridium4j.core.bean.BeanPool}.
 */
@Documented
@Target({ ElementType.TYPE, ElementType.METHOD, ElementType.ANNOTATION_TYPE })
@Retention(RetentionPolicy.RUNTIME)
public @interface RequiresMissingBean {

  /**
   * Bean types that must not have an active non-default bean in the pool.
   *
   * @return disallowed bean types
   */
  Class<?>[] value();
}
