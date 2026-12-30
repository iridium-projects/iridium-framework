package io.iridium4j.core.component;

import io.iridium4j.codegen.Register;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a type as a managed Middleware.
 *
 * <p>
 * Components are discovered by the bean processor and registered in the
 * {@link io.iridium4j.core.bean.BeanPool}. This annotation is
 * meta-annotated
 * with {@code @Register}, so component types and their beans are generated at
 * compile time.
 */
@Register
@Target({ ElementType.TYPE, ElementType.METHOD, ElementType.ANNOTATION_TYPE })
@Retention(RetentionPolicy.RUNTIME)
public @interface Middleware {

  /**
   * Execution priority of the middleware; lower values run earlier.
   *
   * @return the middleware priority, defaulting to {@code 0}
   */
  int priority() default 0;

}
