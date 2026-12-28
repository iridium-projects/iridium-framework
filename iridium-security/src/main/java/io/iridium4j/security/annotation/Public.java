package io.iridium4j.security.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a controller, handler method, or composed stereotype as explicitly
 * public, bypassing class-level authentication/authorization rules and
 * {@code iridium.security.default-deny}.
 *
 * <p>Combining {@code @Public} with authentication, role, or policy rules on
 * the same declaration is rejected at compile time.
 */
@Documented
@Target({ ElementType.TYPE, ElementType.METHOD, ElementType.ANNOTATION_TYPE })
@Retention(RetentionPolicy.RUNTIME)
public @interface Public {
}
