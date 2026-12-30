package io.iridium4j.core.condition;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Container annotation for repeated {@link RequiresProperty} declarations.
 */
@Documented
@Target({ ElementType.TYPE, ElementType.METHOD, ElementType.ANNOTATION_TYPE })
@Retention(RetentionPolicy.RUNTIME)
public @interface RequiresProperties {

  /**
   * The repeated {@link RequiresProperty} conditions.
   *
   * @return array of property conditions
   */
  RequiresProperty[] value();
}
