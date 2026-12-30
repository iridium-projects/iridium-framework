package io.iridium4j.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a controller method invoked when a WebSocket connection opens.
 *
 * <p>The method must have no parameters and return {@code void} or a message to
 * send to the newly connected client.
 */
@Target({ ElementType.METHOD, ElementType.ANNOTATION_TYPE })
@Retention(RetentionPolicy.CLASS)
public @interface OnOpen {
}
