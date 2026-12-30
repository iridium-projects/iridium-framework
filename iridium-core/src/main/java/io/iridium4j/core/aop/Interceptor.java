package io.iridium4j.core.aop;

import io.iridium4j.codegen.Register;

import java.lang.annotation.Annotation;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a {@link MethodInterceptor} bean and associates it with one or more
 * {@link InterceptorBinding} annotations and an ordering priority.
 */
@Documented
@Register
@Target({ ElementType.TYPE, ElementType.ANNOTATION_TYPE })
@Retention(RetentionPolicy.RUNTIME)
public @interface Interceptor {

  /**
   * {@link InterceptorBinding} annotation types handled by this interceptor.
   *
   * @return bound annotation types
   */
  Class<? extends Annotation>[] value() default {};

  /**
   * Execution priority; lower values run outermost (first on entry, last on exit).
   *
   * @return priority, defaulting to {@code 0}
   */
  int priority() default 0;
}
