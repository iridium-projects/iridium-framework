package io.iridium4j.core.aop;

import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Immutable compile-time descriptor for an intercepted bean method.
 *
 * <p>Instances are pre-computed once in generated proxy {@code static final}
 * fields, avoiding reflection on hot invocation paths. Annotation lookups are
 * cached per descriptor after first access and support transitive runtime
 * meta-annotations.
 */
public final class InterceptedMethod {

  private final Class<?> targetType;
  private final String name;
  private final Class<?> returnType;
  private final List<String> parameterNames;
  private final List<Class<?>> parameterTypes;
  private final ConcurrentHashMap<Class<? extends Annotation>, Optional<Annotation>> annotationCache =
    new ConcurrentHashMap<>();
  private volatile Method resolvedMethod;

  /**
   * Creates an immutable intercepted method descriptor.
   *
   * @param targetType     the declaring bean class (superclass of the generated proxy)
   * @param name           the method simple name
   * @param returnType     the method return type
   * @param parameterNames the declared parameter names in order
   * @param parameterTypes the declared parameter types in order
   */
  public InterceptedMethod(
    final Class<?> targetType,
    final String name,
    final Class<?> returnType,
    final List<String> parameterNames,
    final List<Class<?>> parameterTypes
  ) {
    this.targetType = Objects.requireNonNull(targetType, "targetType must not be null");
    this.name = Objects.requireNonNull(name, "name must not be null");
    this.returnType = Objects.requireNonNull(returnType, "returnType must not be null");
    this.parameterNames = List.copyOf(Objects.requireNonNull(parameterNames, "parameterNames must not be null"));
    this.parameterTypes = List.copyOf(Objects.requireNonNull(parameterTypes, "parameterTypes must not be null"));
  }

  /**
   * Returns the target bean class.
   *
   * @return declaring bean class
   */
  public Class<?> targetType() {
    return this.targetType;
  }

  /**
   * Returns the method name.
   *
   * @return method name
   */
  public String name() {
    return this.name;
  }

  /**
   * Returns the method return type.
   *
   * @return return type
   */
  public Class<?> returnType() {
    return this.returnType;
  }

  /**
   * Returns the declared parameter names in order.
   *
   * @return immutable parameter name list
   */
  public List<String> parameterNames() {
    return this.parameterNames;
  }

  /**
   * Returns the declared parameter types in order.
   *
   * @return immutable parameter type list
   */
  public List<Class<?>> parameterTypes() {
    return this.parameterTypes;
  }

  /**
   * Lazily resolves and caches the reflective {@link Method} on
   * {@link #targetType()}.
   *
   * @return the declared reflective method
   */
  public Method reflectionMethod() {
    Method cached = this.resolvedMethod;
    if (cached != null) {
      return cached;
    }
    final Class<?>[] params = this.parameterTypes.toArray(Class<?>[]::new);
    Class<?> current = this.targetType;
    while (current != null) {
      try {
        cached = current.getDeclaredMethod(this.name, params);
        this.resolvedMethod = cached;
        return cached;
      } catch (final NoSuchMethodException ignored) {
        current = current.getSuperclass();
      }
    }
    throw new IllegalStateException(
      "Could not resolve intercepted method " + this.targetType.getName() + "#" + this.name
    );
  }

  /**
   * Finds an annotation on the intercepted method or its target class,
   * traversing runtime meta-annotations transitively and caching the result.
   *
   * @param annotationType the annotation type to look for
   * @param <A>            the annotation type
   * @return the found annotation, or {@code null} when absent
   */
  @SuppressWarnings("unchecked")
  public <A extends Annotation> A findAnnotation(final Class<A> annotationType) {
    Objects.requireNonNull(annotationType, "annotationType must not be null");
    final Optional<Annotation> cached = this.annotationCache.computeIfAbsent(
      annotationType,
      type -> Optional.ofNullable(this.lookupAnnotation(type))
    );
    return (A) cached.orElse(null);
  }

  private <A extends Annotation> A lookupAnnotation(final Class<A> annotationType) {
    final Method method = this.reflectionMethod();
    final A onMethod = findTransitive(method.getAnnotations(), annotationType);
    if (onMethod != null) {
      return onMethod;
    }
    return findTransitive(this.targetType.getAnnotations(), annotationType);
  }

  private static <A extends Annotation> A findTransitive(
    final Annotation[] directAnnotations,
    final Class<A> targetType
  ) {
    final Deque<Annotation> queue = new ArrayDeque<>();
    final Set<Class<? extends Annotation>> visited = new HashSet<>();
    for (final Annotation annotation : directAnnotations) {
      if (targetType.isInstance(annotation)) {
        return targetType.cast(annotation);
      }
      if (visited.add(annotation.annotationType())) {
        queue.addLast(annotation);
      }
    }

    while (!queue.isEmpty()) {
      final Annotation current = queue.removeFirst();
      final Class<? extends Annotation> currentType = current.annotationType();
      if (currentType.getName().startsWith("java.lang.annotation.")) {
        continue;
      }
      for (final Annotation meta : currentType.getAnnotations()) {
        if (targetType.isInstance(meta)) {
          return targetType.cast(meta);
        }
        if (visited.add(meta.annotationType())) {
          queue.addLast(meta);
        }
      }
    }
    return null;
  }
}
