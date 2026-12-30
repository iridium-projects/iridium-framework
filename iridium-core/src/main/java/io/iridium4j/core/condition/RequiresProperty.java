package io.iridium4j.core.condition;

import io.iridium4j.codegen.AliasFor;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Activates a bean, factory method, controller, or route handler only when the
 * specified configuration property satisfies the condition.
 */
@Documented
@Repeatable(RequiresProperties.class)
@Target({ ElementType.TYPE, ElementType.METHOD, ElementType.ANNOTATION_TYPE })
@Retention(RetentionPolicy.RUNTIME)
public @interface RequiresProperty {

  /**
   * Alias for {@link #name()}.
   *
   * @return the configuration property key
   */
  @AliasFor("name")
  String value() default "";

  /**
   * The configuration property key to inspect.
   *
   * @return the configuration property key
   */
  @AliasFor("value")
  String name() default "";

  /**
   * Expected property value. When empty, any non-false present value matches.
   *
   * @return expected value, or empty string for presence/truthy check
   */
  String havingValue() default "";

  /**
   * Whether the condition matches when the property is not configured.
   *
   * @return {@code true} to match when absent
   */
  boolean matchIfMissing() default false;
}
