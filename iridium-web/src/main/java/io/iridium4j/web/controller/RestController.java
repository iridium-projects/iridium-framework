package io.iridium4j.web.controller;

import io.iridium4j.codegen.Register;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Annotation used to mark rest controllers. Makes controller class a dependency
 * injection target.
 */
@Register(inherited = true)
@Target({ ElementType.TYPE, ElementType.ANNOTATION_TYPE })
@Retention(RetentionPolicy.CLASS)
public @interface RestController {

  /**
   * Route prefix all controller methods append to
   */
  String value() default "";
}
