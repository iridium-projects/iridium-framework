package io.iridium4j.test;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Replaces the bean of the annotated field's type in the test
 * {@link io.iridium4j.core.context.ApplicationContext} with a Mockito mock and
 * injects that mock into the field.
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
public @interface MockBean {
}
