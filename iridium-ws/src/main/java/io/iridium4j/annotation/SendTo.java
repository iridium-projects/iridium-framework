package io.iridium4j.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Routes the value returned by a controller method to a named destination
 * instead of the current connection.
 */
@Target({ ElementType.METHOD, ElementType.ANNOTATION_TYPE })
@Retention(RetentionPolicy.CLASS)
public @interface SendTo {

  /**
   * The logical destination for a message produced by the annotated method.
   *
   * @return the destination name, empty to send to the current connection
   */
  String value() default "";
}
