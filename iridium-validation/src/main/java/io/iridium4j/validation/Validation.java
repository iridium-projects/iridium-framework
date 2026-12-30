package io.iridium4j.validation;

import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.result.Result;

import java.lang.annotation.Annotation;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.RecordComponent;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Entry point for validating objects and escaping their values.
 *
 * <p>Validators are initialized lazily from discovered {@link
 * ValidationRegistrar} services. All methods are thread-safe.
 */
public final class Validation {

  private static final int MAX_DEPTH = 32;
  private static final ThreadLocal<TraversalContext> VALIDATE_CONTEXT = new ThreadLocal<>();
  private static final ThreadLocal<TraversalContext> ESCAPE_CONTEXT = new ThreadLocal<>();

  private static volatile ValidatorRegistry registry = new ValidatorRegistry();
  private static volatile boolean initialized = false;
  private static final ConcurrentHashMap<CustomValidatorKey, ConstraintValidator<Annotation, Object>> CUSTOM_VALIDATORS =
    new ConcurrentHashMap<>();

  private Validation() {
  }

  /**
   * Clears the registry and forces re-initialization on next use. Primarily
   * intended for tests.
   */
  public static void reset() {
    synchronized (Validation.class) {
      registry = new ValidatorRegistry();
      initialized = false;
      CUSTOM_VALIDATORS.clear();
    }
  }

  /**
   * Loads validators from discovered {@link ValidationRegistrar} services. Safe
   * to call repeatedly; only the first call performs work.
   */
  public static void initialize() {
    if (initialized) {
      return;
    }

    synchronized (Validation.class) {
      if (initialized) {
        return;
      }

      registry = loadRegistry();
      initialized = true;
    }
  }

  /**
   * Reloads validators from discovered {@link ValidationRegistrar} services
   * into a fresh registry and swaps it in atomically, keeping existing
   * validators active if loading fails.
   */
  public static void reload() {
    synchronized (Validation.class) {
      final ValidatorRegistry next = loadRegistry();
      registry = next;
      initialized = true;
      CUSTOM_VALIDATORS.clear();
    }
  }

  private static ValidatorRegistry loadRegistry() {
    final ValidatorRegistry next = new ValidatorRegistry();
    for (final ValidationRegistrar registrar : ServiceLoader.load(ValidationRegistrar.class)) {
      registrar.register(next);
    }
    return next;
  }

  /**
   * Validates a value using the validator registered for its runtime type or
   * nearest superclass, or recursively validates elements of arrays,
   * {@link Iterable}s, {@link Map}s, and {@link Optional}s. A {@code null}
   * value produces a single "must not be null" violation.
   *
   * @param value the value to validate
   * @param <T>   the value type
   * @return the value on success, or the collected violations on failure
   */
  public static <T> Result<T, List<ConstraintViolation>> validate(final T value) {
    initialize();

    if (value == null) {
      return Result.err(List.of(new ConstraintViolation("", "must not be null", null)));
    }

    TraversalContext context = VALIDATE_CONTEXT.get();
    final boolean owner = context == null;
    if (owner) {
      context = new TraversalContext();
      VALIDATE_CONTEXT.set(context);
    }

    try {
      return validateWithContext(value, context);
    } finally {
      if (owner) {
        VALIDATE_CONTEXT.remove();
      }
    }
  }

  @SuppressWarnings("unchecked")
  private static <T> Result<T, List<ConstraintViolation>> validateWithContext(
    final T value,
    final TraversalContext context
  ) {
    if (!context.enter(value)) {
      return Result.ok(value);
    }

    try {
      final Validator<T> validator = registry.get((Class<T>) value.getClass());
      if (validator != null) {
        return validator.validate(value);
      }

      if (value instanceof final Object[] array) {
        return validateArray(value, array, context);
      }

      if (value instanceof final Iterable<?> iterable) {
        return validateIterable(value, iterable, context);
      }

      if (value instanceof final Map<?, ?> map) {
        return validateMap(value, map, context);
      }

      if (value instanceof final Optional<?> optional) {
        return validateOptional(value, optional, context);
      }

      return Result.ok(value);
    } finally {
      context.exit(value);
    }
  }

  private static <T> Result<T, List<ConstraintViolation>> validateArray(
    final T value,
    final Object[] array,
    final TraversalContext context
  ) {
    final List<ConstraintViolation> violations = new ArrayList<>();
    for (int i = 0; i < array.length; i++) {
      final String prefix = "[" + i + "]";
      final Object element = array[i];
      if (element == null) {
        violations.add(new ConstraintViolation(prefix, "must not be null", null));
      } else {
        appendPrefixed(violations, prefix, validateWithContext(element, context));
      }
    }

    return violations.isEmpty() ? Result.ok(value) : Result.err(List.copyOf(violations));
  }

  private static <T> Result<T, List<ConstraintViolation>> validateIterable(
    final T value,
    final Iterable<?> iterable,
    final TraversalContext context
  ) {
    final List<ConstraintViolation> violations = new ArrayList<>();
    int index = 0;
    for (final Object element : iterable) {
      final String prefix = "[" + index + "]";
      if (element == null) {
        violations.add(new ConstraintViolation(prefix, "must not be null", null));
      } else {
        appendPrefixed(violations, prefix, validateWithContext(element, context));
      }
      index++;
    }

    return violations.isEmpty() ? Result.ok(value) : Result.err(List.copyOf(violations));
  }

  private static <T> Result<T, List<ConstraintViolation>> validateMap(
    final T value,
    final Map<?, ?> map,
    final TraversalContext context
  ) {
    final List<ConstraintViolation> violations = new ArrayList<>();
    for (final Map.Entry<?, ?> entry : map.entrySet()) {
      final String prefix = "[" + String.valueOf(entry.getKey()) + "]";
      final Object entryValue = entry.getValue();
      if (entryValue == null) {
        violations.add(new ConstraintViolation(prefix, "must not be null", null));
      } else {
        appendPrefixed(violations, prefix, validateWithContext(entryValue, context));
      }
    }

    return violations.isEmpty() ? Result.ok(value) : Result.err(List.copyOf(violations));
  }

  private static <T> Result<T, List<ConstraintViolation>> validateOptional(
    final T value,
    final Optional<?> optional,
    final TraversalContext context
  ) {
    if (optional.isEmpty()) {
      return Result.ok(value);
    }

    final Result<?, List<ConstraintViolation>> inner = validateWithContext(optional.get(), context);
    return inner.isErr() ? Result.err(inner.unwrapErr()) : Result.ok(value);
  }

  private static void appendPrefixed(
    final List<ConstraintViolation> target,
    final String prefix,
    final Result<?, List<ConstraintViolation>> result
  ) {
    if (!result.isErr()) {
      return;
    }

    for (final ConstraintViolation violation : result.unwrapErr()) {
      final String field = violation.field();
      final String fullPath;
      if (field == null || field.isEmpty()) {
        fullPath = prefix;
      } else if (field.startsWith("[")) {
        fullPath = prefix + field;
      } else {
        fullPath = prefix + "." + field;
      }

      target.add(new ConstraintViolation(fullPath, violation.message(), violation.invalidValue()));
    }
  }

  /**
   * Cascades validation into a non-null nested field value, prefixing nested
   * violation paths with {@code fieldName} and redacting rejected values when
   * {@code sensitive} is {@code true}.
   *
   * @param nestedValue the nested field value (ignored if {@code null})
   * @param fieldName   the enclosing field name
   * @param sensitive   whether rejected values must be redacted to {@code null}
   * @param violations  target list collecting resulting violations
   */
  public static void cascade(
    final Object nestedValue,
    final String fieldName,
    final boolean sensitive,
    final List<ConstraintViolation> violations
  ) {
    if (nestedValue == null) {
      return;
    }
    final Result<?, List<ConstraintViolation>> nested = validate(nestedValue);
    if (!nested.isErr()) {
      return;
    }
    for (final ConstraintViolation violation : nested.unwrapErr()) {
      final String nestedPath = violation.field();
      final String fullPath;
      if (nestedPath == null || nestedPath.isEmpty()) {
        fullPath = fieldName;
      } else if (nestedPath.startsWith("[")) {
        fullPath = fieldName + nestedPath;
      } else {
        fullPath = fieldName + "." + nestedPath;
      }
      final Object invalidValue = sensitive ? null : violation.invalidValue();
      violations.add(new ConstraintViolation(fullPath, violation.message(), invalidValue));
    }
  }

  /**
   * Evaluates a custom {@link ConstraintValidator} declared via
   * {@link io.iridium4j.validation.annotation.Constraint#validatedBy()}.
   *
   * @param validatorType  the custom validator implementation class
   * @param annotationType the custom constraint annotation type
   * @param ownerType      the class declaring the constrained field
   * @param fieldName      the constrained field name
   * @param fieldValue     the field value to validate
   * @param <A>            the constraint annotation type
   * @param <T>            the field value type
   * @return {@code true} if valid, {@code false} if invalid
   */
  public static <A extends Annotation, T> boolean validateCustom(
    final Class<? extends ConstraintValidator<?, ?>> validatorType,
    final Class<A> annotationType,
    final Class<?> ownerType,
    final String fieldName,
    final T fieldValue
  ) {
    final CustomValidatorKey key = new CustomValidatorKey(validatorType, annotationType, ownerType, fieldName);
    final ConstraintValidator<Annotation, Object> validator = CUSTOM_VALIDATORS.computeIfAbsent(
      key,
      Validation::instantiateAndInitialize
    );
    return validator.isValid(fieldValue);
  }

  @SuppressWarnings({ "unchecked", "rawtypes" })
  private static ConstraintValidator<Annotation, Object> instantiateAndInitialize(final CustomValidatorKey key) {
    final Optional<?> fromPool = BeanPool.instance().find((Class) key.validatorType());
    final ConstraintValidator<Annotation, Object> validator;
    if (fromPool.isPresent()) {
      validator = (ConstraintValidator<Annotation, Object>) fromPool.get();
    } else {
      try {
        final var ctor = key.validatorType().getDeclaredConstructor();
        ctor.setAccessible(true);
        validator = (ConstraintValidator<Annotation, Object>) ctor.newInstance();
      } catch (final Exception failure) {
        throw new IllegalStateException(
          "Failed to instantiate ConstraintValidator " + key.validatorType().getName(),
          failure
        );
      }
    }

    final Annotation constraint = findFieldAnnotation(key.ownerType(), key.fieldName(), key.annotationType());
    if (constraint != null) {
      validator.initialize(constraint);
    }
    return validator;
  }

  private static Annotation findFieldAnnotation(
    final Class<?> ownerType,
    final String fieldName,
    final Class<? extends Annotation> annotationType
  ) {
    if (ownerType.isRecord()) {
      for (final RecordComponent component : ownerType.getRecordComponents()) {
        if (fieldName.equals(component.getName())) {
          final Annotation found = findTransitiveAnnotation(component.getAnnotations(), annotationType);
          if (found != null) {
            return found;
          }
        }
      }
    }

    Class<?> current = ownerType;
    while (current != null && current != Object.class) {
      try {
        final Field field = current.getDeclaredField(fieldName);
        final Annotation found = findTransitiveAnnotation(field.getAnnotations(), annotationType);
        if (found != null) {
          return found;
        }
      } catch (final NoSuchFieldException ignored) {
      }
      current = current.getSuperclass();
    }
    return null;
  }

  private static Annotation findTransitiveAnnotation(
    final Annotation[] direct,
    final Class<? extends Annotation> targetType
  ) {
    final Deque<Annotation> queue = new ArrayDeque<>();
    final Set<Class<? extends Annotation>> visited = new HashSet<>();
    for (final Annotation annotation : direct) {
      if (targetType.isInstance(annotation)) {
        return annotation;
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
          return meta;
        }
        if (visited.add(meta.annotationType())) {
          queue.addLast(meta);
        }
      }
    }
    return null;
  }

  private record CustomValidatorKey(
    Class<? extends ConstraintValidator<?, ?>> validatorType,
    Class<? extends Annotation> annotationType,
    Class<?> ownerType,
    String fieldName
  ) {
  }

  /**
   * Escapes a value using its registered {@link Escaper}, if any, or
   * recursively escapes elements of arrays, {@link List}s, {@link Set}s,
   * {@link Map}s, and {@link Optional}s. Returns the value unchanged when no
   * escaper applies.
   *
   * @param value the value to escape
   * @param <T>   the value type
   * @return the escaped value, or {@code null} if the input was {@code null}
   */
  public static <T> T escape(final T value) {
    initialize();

    if (value == null) {
      return null;
    }

    TraversalContext context = ESCAPE_CONTEXT.get();
    final boolean owner = context == null;
    if (owner) {
      context = new TraversalContext();
      ESCAPE_CONTEXT.set(context);
    }

    try {
      return escapeWithContext(value, context);
    } finally {
      if (owner) {
        ESCAPE_CONTEXT.remove();
      }
    }
  }

  @SuppressWarnings("unchecked")
  private static <T> T escapeWithContext(final T value, final TraversalContext context) {
    if (value == null || !context.enter(value)) {
      return value;
    }

    try {
      final Validator<T> validator = registry.get((Class<T>) value.getClass());
      if (validator instanceof final Escaper<?> escaper) {
        final Escaper<T> typed = (Escaper<T>) escaper;
        return typed.escape(value);
      }

      if (value instanceof final Object[] array) {
        final Class<?> componentType = array.getClass().getComponentType();
        final Object[] copy = (Object[]) Array.newInstance(componentType, array.length);
        for (int i = 0; i < array.length; i++) {
          copy[i] = escapeWithContext(array[i], context);
        }
        return (T) copy;
      }

      if (value instanceof final List<?> list) {
        final List<Object> copy = new ArrayList<>(list.size());
        for (final Object element : list) {
          copy.add(escapeWithContext(element, context));
        }
        return (T) copy;
      }

      if (value instanceof final Set<?> set) {
        final Set<Object> copy = new LinkedHashSet<>(set.size());
        for (final Object element : set) {
          copy.add(escapeWithContext(element, context));
        }
        return (T) copy;
      }

      if (value instanceof final Map<?, ?> map) {
        final Map<Object, Object> copy = new LinkedHashMap<>(map.size());
        for (final Map.Entry<?, ?> entry : map.entrySet()) {
          copy.put(entry.getKey(), escapeWithContext(entry.getValue(), context));
        }
        return (T) copy;
      }

      if (value instanceof final Optional<?> optional) {
        if (optional.isEmpty()) {
          return value;
        }
        return (T) Optional.ofNullable(escapeWithContext(optional.get(), context));
      }

      return value;
    } finally {
      context.exit(value);
    }
  }

  private static final class TraversalContext {

    private final IdentityHashMap<Object, Boolean> active = new IdentityHashMap<>();
    private int depth;

    private boolean enter(final Object value) {
      if (this.depth >= MAX_DEPTH || this.active.containsKey(value)) {
        return false;
      }
      this.active.put(value, Boolean.TRUE);
      this.depth++;
      return true;
    }

    private void exit(final Object value) {
      this.depth--;
      this.active.remove(value);
    }
  }
}
