package io.iridium4j.web.test;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Configures HTTP server behavior and {@link HttpTestClient} wiring for a test
 * class or test method running with an
 * {@link io.iridium4j.core.context.ApplicationContext}.
 */
@Target({ ElementType.TYPE, ElementType.METHOD })
@Retention(RetentionPolicy.RUNTIME)
public @interface WebTest {

  /**
   * Returns the web test environment mode.
   *
   * @return the web environment (defaults to {@link WebEnvironment#RANDOM_PORT})
   */
  WebEnvironment value() default WebEnvironment.RANDOM_PORT;
}
