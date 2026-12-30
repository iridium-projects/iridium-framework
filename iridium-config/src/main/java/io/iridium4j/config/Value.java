package io.iridium4j.config;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Injects a configuration value into a constructor parameter using a
 * placeholder such as {@code ${key}} or {@code ${key:default}}.
 */
@Target({ ElementType.PARAMETER, ElementType.ANNOTATION_TYPE })
@Retention(RetentionPolicy.RUNTIME)
public @interface Value {

  /**
   * The placeholder expression naming the key and an optional fallback.
   *
   * @return the placeholder expression
   */
  String value();
}
