package io.iridium4j.core.component;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a managed bean or {@code @Bean} factory method as a fallback default
 * implementation.
 *
 * <p>Whenever any active non-default bean matches a requested lookup type,
 * {@code @DefaultBean} candidates are automatically shadowed without causing
 * ambiguous-bean or duplicate-bean-name errors.
 */
@Documented
@Target({ ElementType.TYPE, ElementType.METHOD, ElementType.ANNOTATION_TYPE })
@Retention(RetentionPolicy.RUNTIME)
public @interface DefaultBean {
}
