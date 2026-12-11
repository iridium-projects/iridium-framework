package cc.asylum.iridium.validation.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Requests HTML escaping of the annotated field when a record is passed to
 * {@link cc.asylum.iridium.validation.Validation#escape(Object)}.
 */
@Constraint
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface EscapeHtml {
}
