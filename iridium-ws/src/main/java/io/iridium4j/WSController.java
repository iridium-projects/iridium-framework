package io.iridium4j;

import io.iridium4j.codegen.Register;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a WebSocket controller. The value is the endpoint path clients connect
 * to. The class, or an implementation of an annotated interface, is a bean.
 */
@Register(inherited = true)
@Target({ ElementType.TYPE, ElementType.ANNOTATION_TYPE })
@Retention(RetentionPolicy.CLASS)
public @interface WSController {

  /**
   * The endpoint path clients connect to.
   *
   * @return the path, empty to derive it from the controller type
   */
  String value() default "";
}
