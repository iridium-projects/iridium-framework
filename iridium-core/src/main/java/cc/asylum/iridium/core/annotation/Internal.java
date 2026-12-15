package cc.asylum.iridium.core.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Target;

/**
 * Marks a type as internal to the Iridium framework.
 *
 * <p>Internal types are not part of the public API and may change or be removed
 * without notice. Usage of an {@code @Internal} type from outside the framework
 * is reported as a compile-time warning by the annotation processor.
 */
@Target(ElementType.TYPE)
public @interface Internal {
}
