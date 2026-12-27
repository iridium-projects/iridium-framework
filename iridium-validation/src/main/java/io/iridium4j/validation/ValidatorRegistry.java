package io.iridium4j.validation;

import io.iridium4j.core.annotation.Internal;

import java.util.HashMap;
import java.util.Map;

/**
 * Internal registry mapping types to validators. This class is not
 * thread-safe.
 */
@Internal
public final class ValidatorRegistry {

  private final Map<Class<?>, Validator<?>> validators = new HashMap<>();

  /**
   * Registers a validator for a type, replacing any existing entry.
   *
   * @param type      the validated type
   * @param validator the validator
   * @param <T>       the value type
   */
  public <T> void register(final Class<T> type, final Validator<T> validator) {
    this.validators.put(type, validator);
  }

  /**
   * Removes all registered validators.
   */
  public void clear() {
    this.validators.clear();
  }

  /**
   * Returns the validator registered for a type, falling back to the nearest
   * registered superclass validator when no exact match exists.
   *
   * @param type the validated type
   * @param <T>  the value type
   * @return the validator, or {@code null} if none is registered
   */
  @SuppressWarnings("unchecked")
  public <T> Validator<T> get(final Class<T> type) {
    if (type == null) {
      return null;
    }

    final Validator<?> direct = this.validators.get(type);
    if (direct != null) {
      return (Validator<T>) direct;
    }

    Class<?> current = type.getSuperclass();
    while (current != null && current != Object.class) {
      final Validator<?> inherited = this.validators.get(current);
      if (inherited != null) {
        return (Validator<T>) inherited;
      }
      current = current.getSuperclass();
    }

    return null;
  }
}
