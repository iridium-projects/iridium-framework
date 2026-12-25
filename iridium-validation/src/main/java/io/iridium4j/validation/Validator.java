package io.iridium4j.validation;

import io.iridium4j.core.annotation.Internal;
import io.iridium4j.core.result.Result;

import java.util.List;

/**
 * Validates values of a single type. This is an internal SPI implemented by
 * generated validators.
 *
 * @param <T> the value type
 */
@Internal
public interface Validator<T> {

  /**
   * Validates the given value.
   *
   * @param value the value to validate
   * @return the value on success, or the collected violations on failure
   */
  Result<T, List<ConstraintViolation>> validate(final T value);
}
