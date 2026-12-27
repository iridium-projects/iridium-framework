package io.iridium4j.core.component;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Designates the target constructor used by the bean processor when a managed
 * type declares multiple constructors.
 *
 * <p>When a managed type declares only a single constructor, that constructor
 * is selected automatically and {@code @Inject} is optional.
 */
@Target(ElementType.CONSTRUCTOR)
@Retention(RetentionPolicy.RUNTIME)
public @interface Inject {
}
