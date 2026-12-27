package io.iridium4j.validation.test;

import io.iridium4j.core.result.Result;
import io.iridium4j.validation.ConstraintViolation;
import io.iridium4j.validation.Validation;

import java.util.List;

/**
 * Framework-agnostic assertions for {@link Validation}.
 *
 * <p>Throws standard {@link AssertionError} so it can be used with any test
 * runner without requiring JUnit or OpenTest4J on production classpaths.
 */
public final class ValidationAssertions {

  private ValidationAssertions() {
  }

  /**
   * Validates {@code value} with {@link Validation#validate(Object)} and
   * asserts no violations occur.
   *
   * @param value object to validate
   * @param <T>   object type
   * @return the validated object
   */
  public static <T> T assertValid(final T value) {
    final Result<T, List<ConstraintViolation>> result = Validation.validate(value);
    if (result.isErr()) {
      throw new AssertionError(
          String.format("Expected valid value %s but got violation(s): %s", value, result.unwrapErr())
      );
    }
    return result.unwrap();
  }

  /**
   * Validates {@code value} with {@link Validation#validate(Object)}, asserts
   * that validation fails, and returns a fluent {@link ValidationAssertion}.
   *
   * @param value object to validate
   * @return fluent assertion over the violations
   */
  public static ValidationAssertion assertInvalid(final Object value) {
    final Result<Object, List<ConstraintViolation>> result = Validation.validate(value);
    if (result.isOk()) {
      throw new AssertionError(
          String.format("Expected validation failure for %s, but it was valid", value)
      );
    }
    return new ValidationAssertion(result.unwrapErr());
  }
}
