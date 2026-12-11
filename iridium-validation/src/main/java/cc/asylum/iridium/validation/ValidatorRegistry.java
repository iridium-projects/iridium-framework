package cc.asylum.iridium.validation;

import cc.asylum.iridium.core.annotation.Internal;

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
   * @param type the validated type
   * @param validator the validator
   * @param <T> the value type
   */
  public <T> void register(final Class<T> type, final Validator<T> validator) {
    validators.put(type, validator);
  }

  /**
   * Removes all registered validators.
   */
  public void clear() {
    validators.clear();
  }

  /**
   * Returns the validator registered for a type.
   *
   * @param type the validated type
   * @param <T> the value type
   * @return the validator, or {@code null} if none is registered
   */
  @SuppressWarnings("unchecked")
  public <T> Validator<T> get(final Class<T> type) {
    return (Validator<T>) validators.get(type);
  }
}
