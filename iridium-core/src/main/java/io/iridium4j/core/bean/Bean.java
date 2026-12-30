package io.iridium4j.core.bean;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a method as a bean factory.
 *
 * <p>Annotated methods must be declared on a type also annotated with
 * {@code @Register}. The method name becomes the bean name, and the bean is
 * created by invoking the method on the registered enclosing instance.
 */
@Target({ ElementType.METHOD, ElementType.ANNOTATION_TYPE })
@Retention(RetentionPolicy.RUNTIME)
public @interface Bean {
}
