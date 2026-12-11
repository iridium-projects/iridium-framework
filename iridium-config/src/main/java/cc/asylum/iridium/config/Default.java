package cc.asylum.iridium.config;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target({ ElementType.PARAMETER, ElementType.RECORD_COMPONENT })
@Retention(RetentionPolicy.RUNTIME)
/**
 * Declares a fallback value for a configuration property or record component
 * when the key is not defined.
 */
public @interface Default {

  /**
   * The fallback value, parsed as the target type.
   */
  String value();
}
