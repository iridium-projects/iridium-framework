package io.iridium4j.config;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a class or record as a configuration properties type that is bound from
 * the configuration under a prefix.
 */
@Target({ ElementType.TYPE, ElementType.ANNOTATION_TYPE })
@Retention(RetentionPolicy.RUNTIME)
public @interface ConfigurationProperties {

  /**
   * Prefix of the configuration keys bound to the type; empty for the root.
   *
   * @return the configuration key prefix, defaulting to {@code ""}
   */
  String value() default "";
}
