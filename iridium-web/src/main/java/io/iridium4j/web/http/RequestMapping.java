package io.iridium4j.web.http;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares the HTTP path, content type and method of a generated client
 * method.
 */
@Target({ ElementType.METHOD, ElementType.ANNOTATION_TYPE })
@Retention(RetentionPolicy.CLASS)
public @interface RequestMapping {

  /**
   * Request path, which may contain {@code {name}} path variables.
   *
   * @return the request path
   */
  String value();

  /**
   * Content type sent with the request body.
   *
   * @return the content type, empty by default to infer it from the body
   */
  String contentType() default "";

  /**
   * HTTP method used for the request.
   *
   * @return the method, {@link RequestMethod#GET} by default
   */
  RequestMethod method() default RequestMethod.GET;
}
