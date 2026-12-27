package io.iridium4j.test;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Injects a bean from the active
 * {@link io.iridium4j.core.context.ApplicationContext} into a test class field.
 *
 * <p>Supports {@link io.iridium4j.core.context.ApplicationContext},
 * {@link io.iridium4j.core.bean.BeanPool}, server configurations, test clients,
 * and any managed application bean.
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
public @interface InjectBean {

  /**
   * Optional explicit bean name to resolve instead of looking up by field type.
   *
   * @return bean name, or empty string for type-based lookup
   */
  String value() default "";
}
