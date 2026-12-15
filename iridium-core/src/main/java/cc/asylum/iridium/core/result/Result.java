package cc.asylum.iridium.core.result;

import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * A value that is either a success ({@link Ok}) or a failure ({@link Err}).
 *
 * <p>{@code Result<T, E>} carries either a value of type {@code T} or an error of
 * type {@code E}. Success and error values are never {@code null}. Operations
 * such as {@link #map} transform only the present branch.
 *
 * @param <T> the success value type
 * @param <E> the error value type
 */
public sealed interface Result<T, E> permits Ok, Err {

  /**
   * Creates a successful result.
   *
   * @param value the success value, must not be {@code null}
   * @param <T> the success value type
   * @param <E> the error value type
   * @return a new {@link Ok}
   */
  static <T, E> Result<T, E> ok(final T value) {
    return new Ok<>(value);
  }

  /**
   * Creates a failed result.
   *
   * @param error the error value, must not be {@code null}
   * @param <T> the success value type
   * @param <E> the error value type
   * @return a new {@link Err}
   */
  static <T, E> Result<T, E> err(final E error) {
    return new Err<>(error);
  }

  /**
   * Returns whether this result is a success.
   *
   * @return {@code true} for {@link Ok}, {@code false} for {@link Err}
   */
  boolean isOk();

  /**
   * Returns whether this result is a failure.
   *
   * @return {@code true} for {@link Err}, {@code false} for {@link Ok}
   */
  default boolean isErr() {
    return !isOk();
  }

  /**
   * Returns the success value.
   *
   * @return the success value
   * @throws java.util.NoSuchElementException if this is an {@link Err}
   */
  T unwrap();

  /**
   * Returns the success value, or the given default when this is an {@link Err}.
   *
   * @param defaultValue the value to return on failure
   * @return the success value or {@code defaultValue}
   */
  T unwrapOr(final T defaultValue);

  /**
   * Returns the success value, or computes one from the error on failure.
   *
   * @param fn the function applied to the error when this is an {@link Err}
   * @return the success value or the computed value
   */
  T unwrapOrElse(final Function<E, T> fn);

  /**
   * Returns the error value.
   *
   * @return the error value
   * @throws java.util.NoSuchElementException if this is an {@link Ok}
   */
  E unwrapErr();

  /**
   * Transforms the success value, leaving an {@link Err} unchanged.
   *
   * @param fn the mapping function for the success value
   * @param <U> the mapped value type
   * @return a result containing the mapped value or the original error
   */
  <U> Result<U, E> map(final Function<T, U> fn);

  /**
   * Transforms the error value, leaving an {@link Ok} unchanged.
   *
   * @param fn the mapping function for the error value
   * @param <F> the mapped error type
   * @return a result containing the original value or the mapped error
   */
  <F> Result<T, F> mapErr(final Function<E, F> fn);

  /**
   * Transforms the success value with a function that itself returns a result.
   *
   * @param fn the mapping function for the success value
   * @param <U> the resulting success value type
   * @return the produced result, or the original error
   */
  <U> Result<U, E> flatMap(final Function<T, Result<U, E>> fn);

  /**
   * Runs an action on the success value when present.
   *
   * @param action the action applied to the success value
   * @return this result
   */
  Result<T, E> ifOk(final Consumer<T> action);

  /**
   * Runs an action on the error value when present.
   *
   * @param action the action applied to the error value
   * @return this result
   */
  Result<T, E> ifErr(final Consumer<E> action);

  /**
   * Returns the success value as an {@link Optional}.
   *
   * @return an optional containing the success value, or empty on failure
   */
  Optional<T> ok();

  /**
   * Returns the error value as an {@link Optional}.
   *
   * @return an optional containing the error value, or empty on success
   */
  Optional<E> err();

  /**
   * Runs a throwing supplier and captures its outcome as a result.
   *
   * <p>Any thrown {@link Throwable} is cast to the declared error type and
   * returned as an {@link Err}.
   *
   * @param supplier the operation to run
   * @param <T> the success value type
   * @param <X> the error type
   * @return an {@link Ok} with the supplied value, or an {@link Err} with the throwable
   */
  static <T, X extends Throwable> Result<T, X> of(
    final ThrowingSupplier<T, X> supplier) {
    try {
      return ok(supplier.get());
    } catch (Throwable e) {
      @SuppressWarnings("unchecked")
      X error = (X) e;
      return err(error);
    }
  }
}
