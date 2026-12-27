package io.iridium4j.test;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Registers the return value of a test class method or the value of a test
 * class field as a replacement bean in the test
 * {@link io.iridium4j.core.context.ApplicationContext}.
 */
@Target({ ElementType.METHOD, ElementType.FIELD })
@Retention(RetentionPolicy.RUNTIME)
public @interface TestBean {
}
