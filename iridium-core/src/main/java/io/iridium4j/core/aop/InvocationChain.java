package io.iridium4j.core.aop;

import io.iridium4j.core.bean.BeanPool;

import java.lang.annotation.Annotation;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Default {@link InvocationContext} implementation executing an ordered list of
 * {@link MethodInterceptor}s around a terminal super-method invocation.
 */
public final class InvocationChain implements InvocationContext {

  private final Object target;
  private final InterceptedMethod method;
  private final Object[] arguments;
  private final List<MethodInterceptor> interceptors;
  private final TargetInvocation terminal;
  private int index;

  /**
   * Functional interface representing the terminal {@code super.<method>(...)}
   * call inside a generated proxy.
   */
  @FunctionalInterface
  public interface TargetInvocation {

    /**
     * Executes the underlying target method.
     *
     * @return return value, or {@code null} for {@code void} methods
     * @throws Throwable if the target method throws
     */
    Object invoke() throws Throwable;
  }

  /**
   * Creates a new invocation chain.
   *
   * @param target       the target bean instance
   * @param method       the pre-computed method descriptor
   * @param arguments    the invocation arguments
   * @param interceptors the ordered interceptors to execute
   * @param terminal     the underlying target method invocation
   */
  public InvocationChain(
    final Object target,
    final InterceptedMethod method,
    final Object[] arguments,
    final List<MethodInterceptor> interceptors,
    final TargetInvocation terminal
  ) {
    this.target = Objects.requireNonNull(target, "target must not be null");
    this.method = Objects.requireNonNull(method, "method must not be null");
    this.arguments = arguments == null ? new Object[0] : arguments;
    this.interceptors = interceptors == null ? List.of() : interceptors;
    this.terminal = Objects.requireNonNull(terminal, "terminal must not be null");
  }

  @Override
  public Object target() {
    return this.target;
  }

  @Override
  public InterceptedMethod method() {
    return this.method;
  }

  @Override
  public Object[] arguments() {
    return this.arguments;
  }

  @Override
  public Object proceed() throws Exception {
    if (this.index < this.interceptors.size()) {
      final MethodInterceptor next = this.interceptors.get(this.index++);
      return next.intercept(this);
    }
    try {
      return this.terminal.invoke();
    } catch (final Exception | Error failure) {
      throw failure;
    } catch (final Throwable failure) {
      throw new RuntimeException(failure);
    }
  }

  /**
   * Executes an interceptor chain, propagating checked {@link Exception}s and
   * {@link Error}s directly.
   *
   * @param target       the target bean instance
   * @param method       the pre-computed method descriptor
   * @param arguments    the invocation arguments
   * @param interceptors the ordered interceptors
   * @param terminal     the underlying target method invocation
   * @return invocation result
   * @throws Exception if any interceptor or the target method throws
   */
  public static Object invoke(
    final Object target,
    final InterceptedMethod method,
    final Object[] arguments,
    final List<MethodInterceptor> interceptors,
    final TargetInvocation terminal
  ) throws Exception {
    if (interceptors == null || interceptors.isEmpty()) {
      try {
        return terminal.invoke();
      } catch (final Exception | Error failure) {
        throw failure;
      } catch (final Throwable failure) {
        throw new RuntimeException(failure);
      }
    }
    return new InvocationChain(target, method, arguments, interceptors, terminal).proceed();
  }

  /**
   * Functional interface representing a {@code void} terminal
   * {@code super.<method>(...)} call inside a generated proxy.
   */
  @FunctionalInterface
  public interface VoidTargetInvocation {

    /**
     * Executes the underlying {@code void} target method.
     *
     * @throws Throwable if the target method throws
     */
    void invoke() throws Throwable;
  }

  /**
   * Executes an interceptor chain for a {@code void} method, propagating
   * checked {@link Exception}s and {@link Error}s directly.
   *
   * @param target       the target bean instance
   * @param method       the pre-computed method descriptor
   * @param arguments    the invocation arguments
   * @param interceptors the ordered interceptors
   * @param terminal     the underlying target method invocation
   * @throws Exception if any interceptor or the target method throws
   */
  public static void invokeVoid(
    final Object target,
    final InterceptedMethod method,
    final Object[] arguments,
    final List<MethodInterceptor> interceptors,
    final VoidTargetInvocation terminal
  ) throws Exception {
    invoke(target, method, arguments, interceptors, () -> {
      terminal.invoke();
      return null;
    });
  }

  /**
   * Executes an interceptor chain for a {@code void} method that does not
   * declare checked exceptions.
   *
   * @param target       the target bean instance
   * @param method       the pre-computed method descriptor
   * @param arguments    the invocation arguments
   * @param interceptors the ordered interceptors
   * @param terminal     the underlying target method invocation
   */
  public static void invokeVoidUnchecked(
    final Object target,
    final InterceptedMethod method,
    final Object[] arguments,
    final List<MethodInterceptor> interceptors,
    final VoidTargetInvocation terminal
  ) {
    invokeUnchecked(target, method, arguments, interceptors, () -> {
      terminal.invoke();
      return null;
    });
  }

  /**
   * Executes an interceptor chain for methods that do not declare checked
   * exceptions, rethrowing {@link RuntimeException}s and {@link Error}s
   * directly and wrapping unexpected checked exceptions in a
   * {@link RuntimeException}.
   *
   * @param target       the target bean instance
   * @param method       the pre-computed method descriptor
   * @param arguments    the invocation arguments
   * @param interceptors the ordered interceptors
   * @param terminal     the underlying target method invocation
   * @return invocation result
   */
  public static Object invokeUnchecked(
    final Object target,
    final InterceptedMethod method,
    final Object[] arguments,
    final List<MethodInterceptor> interceptors,
    final TargetInvocation terminal
  ) {
    try {
      return invoke(target, method, arguments, interceptors, terminal);
    } catch (final RuntimeException | Error failure) {
      throw failure;
    } catch (final Throwable failure) {
      throw new RuntimeException(failure);
    }
  }

  /**
   * Resolves all {@link MethodInterceptor} beans from {@code pool} whose
   * {@link Interceptor} annotation binds to any of {@code bindingTypes},
   * sorted by {@link Interceptor#priority()}.
   *
   * @param pool         the active bean pool
   * @param bindingTypes the binding annotation types present on the method/class
   * @return ordered list of matching interceptors
   */
  @SafeVarargs
  public static List<MethodInterceptor> resolveForBindings(
    final BeanPool pool,
    final Class<? extends Annotation>... bindingTypes
  ) {
    if (pool == null || bindingTypes == null || bindingTypes.length == 0) {
      return List.of();
    }
    final List<MethodInterceptor> matched = new ArrayList<>();
    for (final MethodInterceptor candidate : pool.all(MethodInterceptor.class)) {
      final Interceptor meta = candidate.getClass().getAnnotation(Interceptor.class);
      if (meta == null) {
        continue;
      }
      if (matchesAny(meta.value(), bindingTypes)) {
        matched.add(candidate);
      }
    }
    matched.sort(Comparator.comparingInt(interceptor -> {
      final Interceptor meta = interceptor.getClass().getAnnotation(Interceptor.class);
      return meta == null ? 0 : meta.priority();
    }));
    return List.copyOf(matched);
  }

  private static boolean matchesAny(
    final Class<? extends Annotation>[] declared,
    final Class<? extends Annotation>[] requested
  ) {
    for (final Class<? extends Annotation> item : declared) {
      for (final Class<? extends Annotation> target : requested) {
        if (item.equals(target)) {
          return true;
        }
      }
    }
    return false;
  }
}
