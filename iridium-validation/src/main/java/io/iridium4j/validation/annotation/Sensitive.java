package io.iridium4j.validation.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a field, parameter, or record component as sensitive so its rejected
 * value is redacted ({@code null}) in {@link
 * io.iridium4j.validation.ConstraintViolation} reports.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT, ElementType.ANNOTATION_TYPE })
public @interface Sensitive {
}
