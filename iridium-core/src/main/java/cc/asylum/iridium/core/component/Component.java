package cc.asylum.iridium.core.component;

import cc.asylum.iridium.codegen.Register;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a type as a managed component.
 *
 * <p>
 * Components are discovered by the bean processor and registered in the
 * {@link cc.asylum.iridium.core.bean.BeanPool}. This annotation is
 * meta-annotated
 * with {@code @Register}, so component types and their beans are generated at
 * compile time.
 */
@Register
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface Component {
}
