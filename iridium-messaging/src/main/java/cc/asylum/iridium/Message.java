package cc.asylum.iridium;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Optional name for a WebSocket message type. Without a value the fully
 * qualified class name is used on the wire.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface Message {

  /**
   * The message name used on the wire.
   *
   * @return the explicit name, or an empty string to fall back to the fully
   *     qualified class name
   */
  String value() default "";
}
