package io.iridium4j.web.controller.parameter;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Binds a controller parameter to a query-string parameter.
 */
@RequestBinding(BindingSource.QUERY)
@Target({ ElementType.PARAMETER, ElementType.ANNOTATION_TYPE })
@Retention(RetentionPolicy.CLASS)
public @interface RequestParam {

  /**
   * Name of the query parameter.
   *
   * @return the parameter name, empty by default to use the parameter name
   */
  String value() default "";

  /**
   * Whether the parameter must be present.
   *
   * @return {@code true} if absence is a bad request, {@code true} by default
   */
  boolean required() default true;

  /**
   * Value used when the parameter is absent.
   *
   * @return the default value, empty by default
   */
  String defaultValue() default "";
}
