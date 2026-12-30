package io.iridium4j.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a controller method that handles an inbound message, or a method
 * parameter that supplies a message.
 *
 * <p>When placed on a method the message type may be declared with
 * {@link #value()} or inferred from the parameter.
 */
@Target({ ElementType.METHOD, ElementType.PARAMETER, ElementType.ANNOTATION_TYPE })
@Retention(RetentionPolicy.CLASS)
public @interface OnMessage {

  /**
   * The message type handled by an annotated method or parameter.
   *
   * @return the message class, or {@code void.class} to infer it from the
   *     method or parameter type
   */
  Class<?> value() default void.class;
}
