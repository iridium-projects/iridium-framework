package io.iridium4j.core.test;

import io.iridium4j.core.result.Result;
import lombok.NonNull;

import java.util.Objects;

/**
 * Framework-agnostic assertions for {@link Result}.
 *
 * <p>Throws standard {@link AssertionError} so it can be used with any test
 * runner without requiring JUnit or OpenTest4J on production classpaths.
 */
public final class ResultAssertions {

  private ResultAssertions() {
  }

  /**
   * Asserts that {@code result} is {@code Ok} and returns its value.
   *
   * @param result result to assert
   * @param <T>    success type
   * @param <E>    error type
   * @return the unwrapped success value
   */
  public static <T, E> T assertOk(final @NonNull Result<T, E> result) {
    if (result.isErr()) {
      final E error = result.unwrapErr();
      final Throwable cause = error instanceof final Throwable throwable ? throwable : null;

      throw new AssertionError(
        String.format("Expected Result.ok(...) but got Result.err(%s)", error),
        cause
      );
    }
    return result.unwrap();
  }

  /**
   * Asserts that {@code result} is {@code Ok} with a value equal to
   * {@code expected}.
   *
   * @param expected expected success value
   * @param result   result to assert
   * @param <T>      success type
   * @param <E>      error type
   */
  public static <T, E> void assertOk(final T expected, final Result<T, E> result) {
    final T actual = assertOk(result);
    if (!Objects.equals(expected, actual)) {
      throw new AssertionError(
        String.format("Expected Result.ok(%s) but got Result.ok(%s)", expected, actual)
      );
    }
  }

  /**
   * Asserts that {@code result} is {@code Err} and returns its error.
   *
   * @param result result to assert
   * @param <T>    success type
   * @param <E>    error type
   * @return the unwrapped error value
   */
  public static <T, E> E assertErr(final @NonNull Result<T, E> result) {
    if (result.isOk()) {
      throw new AssertionError(
        String.format("Expected Result.err(...) but got Result.ok(%s)", result.unwrap())
      );
    }
    return result.unwrapErr();
  }

  /**
   * Asserts that {@code result} is {@code Err} and its error is an instance of
   * {@code errorType}.
   *
   * @param errorType expected error class
   * @param result    result to assert
   * @param <T>       success type
   * @param <E>       error type
   * @param <X>       expected error subtype
   * @return the cast error value
   */
  public static <T, E, X extends E> X assertErrInstanceOf(
    final @NonNull Class<X> errorType,
    final Result<T, E> result
  ) {
    final E error = assertErr(result);
    if (!errorType.isInstance(error)) {
      final var message = String.format("Expected Result.err of type %s but got %s (%s)",
        errorType.getName(),
        error.getClass().getName(),
        error
      );

      throw new AssertionError(message);
    }

    return errorType.cast(error);
  }
}
