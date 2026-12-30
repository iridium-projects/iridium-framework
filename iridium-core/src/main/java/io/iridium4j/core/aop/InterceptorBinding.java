package io.iridium4j.core.aop;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Meta-annotation marking an annotation as a compile-time method interception
 * binding.
 *
 * <p>When a managed bean type or any of its overridable methods carries an
 * annotation meta-annotated with {@code @InterceptorBinding}, Iridium's bean
 * processor generates a zero-reflection subclass proxy invoking the bound
 * {@link MethodInterceptor} chain around {@code super.<method>(...)}.
 */
@Documented
@Target(ElementType.ANNOTATION_TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface InterceptorBinding {

  /**
   * Optional explicit {@link MethodInterceptor} bean types bound to this
   * annotation. When empty, {@link Interceptor}-annotated beans declaring this
   * binding annotation are resolved from the {@link io.iridium4j.core.bean.BeanPool}.
   *
   * @return bound interceptor types
   */
  Class<? extends MethodInterceptor>[] value() default {};
}
