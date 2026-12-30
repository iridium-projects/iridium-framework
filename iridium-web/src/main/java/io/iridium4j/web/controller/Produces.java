package io.iridium4j.web.controller;

import io.iridium4j.web.response.ResponseType;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares the response type a controller method produces.
 */
@Target({ ElementType.METHOD, ElementType.ANNOTATION_TYPE })
@Retention(RetentionPolicy.CLASS)
public @interface Produces {

  /**
   * Response type produced by the method; only {@link ResponseType#JSON} and
   * {@link ResponseType#XML} are supported.
   *
   * @return the response type, {@link ResponseType#JSON} by default
   */
  ResponseType value() default ResponseType.JSON;
}
