package io.iridium4j.core.aop;

import java.lang.annotation.Annotation;
import java.util.List;

/**
 * Context for an intercepted method invocation passed through a chain of
 * {@link MethodInterceptor}s.
 */
public interface InvocationContext {

  /**
   * Returns the target bean instance being invoked.
   *
   * @return the target bean
   */
  Object target();

  /**
   * Returns the immutable metadata for the intercepted method.
   *
   * @return intercepted method descriptor
   */
  InterceptedMethod method();

  /**
   * Returns the mutable argument array passed to the method invocation.
   *
   * @return argument array
   */
  Object[] arguments();

  /**
   * Proceeds to the next interceptor in the chain, or invokes the underlying
   * target method when all interceptors have run.
   *
   * @return the invocation result (or {@code null} for {@code void} methods)
   * @throws Exception if a downstream interceptor or the target method throws
   */
  Object proceed() throws Exception;

  /**
   * Returns the declared parameter names of the intercepted method.
   *
   * @return immutable list of parameter names
   */
  default List<String> parameterNames() {
    return this.method().parameterNames();
  }

  /**
   * Finds an annotation on the intercepted method or its declaring bean type,
   * walking runtime meta-annotations transitively.
   *
   * @param annotationType the annotation type to find
   * @param <A>            the annotation type
   * @return the annotation, or {@code null} when absent
   */
  default <A extends Annotation> A findAnnotation(final Class<A> annotationType) {
    return this.method().findAnnotation(annotationType);
  }
}
