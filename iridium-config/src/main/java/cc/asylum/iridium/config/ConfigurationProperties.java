package cc.asylum.iridium.config;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
/**
 * Marks a class or record as a configuration properties type that is bound from
 * the configuration under a prefix.
 */
public @interface ConfigurationProperties {

  /**
   * Prefix of the configuration keys bound to the type; empty for the root.
   */
  String value() default "";
}
