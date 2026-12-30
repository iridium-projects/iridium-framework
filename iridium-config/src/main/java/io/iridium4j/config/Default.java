package io.iridium4j.config;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares a fallback value for a configuration property or record component
 * when the key is not defined.
 */
@Target({ElementType.PARAMETER, ElementType.RECORD_COMPONENT, ElementType.ANNOTATION_TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface Default {

  /**
   * The fallback value, parsed as the target type.
   *
   * @return the fallback value string
   */
  String value();
}
