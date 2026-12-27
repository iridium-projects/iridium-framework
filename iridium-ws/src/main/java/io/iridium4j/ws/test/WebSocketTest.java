package io.iridium4j.ws.test;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Configures WebSocket server behavior and {@link WebSocketTestClient} wiring
 * for a test class or test method running with an
 * {@link io.iridium4j.core.context.ApplicationContext}.
 */
@Target({ ElementType.TYPE, ElementType.METHOD })
@Retention(RetentionPolicy.RUNTIME)
public @interface WebSocketTest {

  /**
   * Returns the WebSocket test environment mode.
   *
   * @return the WebSocket environment (defaults to {@link WebSocketEnvironment#RANDOM_PORT})
   */
  WebSocketEnvironment value() default WebSocketEnvironment.RANDOM_PORT;
}
