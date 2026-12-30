package io.iridium4j.web.controller.parameter;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Binds a controller parameter to a path variable.
 */
@RequestBinding(BindingSource.PATH)
@Target({ ElementType.PARAMETER, ElementType.ANNOTATION_TYPE })
@Retention(RetentionPolicy.CLASS)
public @interface PathVariable {

  /**
   * Name of the path variable.
   *
   * @return the variable name, empty by default to use the parameter name
   */
  String value() default "";
}
