package io.iridium4j.web.controller.mapping;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a controller method as handling HTTP {@code PATCH} requests.
 */
@HttpMapping(method = "PATCH")
@Target({ ElementType.METHOD, ElementType.ANNOTATION_TYPE })
@Retention(RetentionPolicy.CLASS)
public @interface PATCH {

  /**
   * Route path relative to the controller prefix.
   *
   * @return the path, empty by default
   */
  String value() default "";
}
