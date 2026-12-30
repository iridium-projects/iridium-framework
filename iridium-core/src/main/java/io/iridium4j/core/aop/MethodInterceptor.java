package io.iridium4j.core.aop;

import io.iridium4j.core.annotation.Spi;

/**
 * Intercepts invocations on managed bean methods carrying an
 * {@link InterceptorBinding} annotation.
 */
@Spi
@FunctionalInterface
public interface MethodInterceptor {

  /**
   * Intercepts a method invocation, typically delegating to
   * {@link InvocationContext#proceed()}.
   *
   * @param context the current invocation context
   * @return the method return value (or {@code null} for {@code void} methods)
   * @throws Exception if the interceptor or underlying target method fails
   */
  Object intercept(final InvocationContext context) throws Exception;
}
