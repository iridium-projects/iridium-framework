package io.iridium4j.web.http;

import io.iridium4j.codegen.AliasFor;
import io.iridium4j.codegen.Register;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks an interface for which a client implementation is generated. Each
 * abstract method must be annotated with {@link RequestMapping}.
 */
@Register(suffix = "Client")
@Target({ ElementType.TYPE, ElementType.ANNOTATION_TYPE })
@Retention(RetentionPolicy.CLASS)
public @interface HttpClient {

  /**
   * Name of the generated client bean.
   *
   * @return the bean name, empty by default to derive from the interface name
   */
  @AliasFor(annotation = Register.class, attribute = "value")
  String value() default "";

  /**
   * Base URL prepended to every request path.
   *
   * @return the base URL
   */
  String url();
}
