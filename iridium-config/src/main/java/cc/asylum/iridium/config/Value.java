package cc.asylum.iridium.config;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
/**
 * Injects a configuration value into a constructor parameter using a
 * placeholder such as {@code ${key}} or {@code ${key:default}}.
 */
public @interface Value {

  /**
   * The placeholder expression naming the key and an optional fallback.
   */
  String value();
}
