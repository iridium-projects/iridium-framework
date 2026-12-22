package cc.asylum.iridium.validation;

import cc.asylum.iridium.core.result.Result;

import java.util.List;
import java.util.ServiceLoader;

/**
 * Entry point for validating objects and escaping their values.
 *
 * <p>Validators are initialized lazily from discovered {@link
 * ValidationRegistrar} services. All methods are thread-safe.
 */
public final class Validation {

  private static volatile ValidatorRegistry registry = new ValidatorRegistry();
  private static volatile boolean initialized = false;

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
   * Validates a value using the validator registered for its runtime type. A
   * {@code null} value produces a single "must not be null" violation.
   *
   * @param value the value to validate
   * @param <T> the value type
   * @return the value on success, or the collected violations on failure
   */
  @SuppressWarnings("unchecked")
  public static <T> Result<T, List<ConstraintViolation>> validate(final T value) {
    initialize();

    if (value == null) {
      return Result.err(List.of(new ConstraintViolation("", "must not be null", null)));
    }

    final Validator<T> validator = registry.get((Class<T>) value.getClass());
    if (validator == null) {
      return Result.ok(value);
    }

    return validator.validate(value);
  }

  /**
   * Escapes a value using its registered {@link Escaper}, if any. Returns the
   * value unchanged when no escaper is registered.
   *
   * @param value the value to escape
   * @param <T> the value type
   * @return the escaped value, or {@code null} if the input was {@code null}
   */
  @SuppressWarnings("unchecked")
  public static <T> T escape(final T value) {
    initialize();

    if (value == null) {
      return null;
    }

    final Validator<T> validator = registry.get((Class<T>) value.getClass());

    if (validator instanceof final Escaper<?> escaper) {
      final Escaper<T> typed = (Escaper<T>) escaper;
      return typed.escape(value);
    }

    return value;
  }
}
