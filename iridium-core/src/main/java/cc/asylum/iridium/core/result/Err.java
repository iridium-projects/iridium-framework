package cc.asylum.iridium.core.result;

import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * A failed {@link Result} holding an error.
 *
 * @param error the error value, never {@code null}
 * @param <T> the success value type
 * @param <E> the error value type
 */
public record Err<T, E>(E error) implements Result<T, E> {

  /**
   * Creates a failed result.
   *
   * @throws IllegalArgumentException if {@code error} is {@code null}
   */
  public Err {
    if (error == null) {
      throw new IllegalArgumentException("Err value must not be null");
    }
  }

  /**
   * {@inheritDoc}
   *
   * @return always {@code false}
   */
  @Override
  public boolean isOk() {
    return false;
  }

  /**
   * {@inheritDoc}
   *
   * @throws NoSuchElementException always, since this is an {@link Err}
   */
  @Override
  public T unwrap() {
    throw new NoSuchElementException("Called unwrap() on Err: " + error);
  }

  /**
   * {@inheritDoc}
   *
   * @return {@code defaultValue}
   */
  @Override
  public T unwrapOr(final T defaultValue) {
    return defaultValue;
  }

  /**
   * {@inheritDoc}
   *
   * @return the value computed from the error
   */
  @Override
  public T unwrapOrElse(final Function<E, T> fn) {
    return fn.apply(error);
  }

  /**
   * {@inheritDoc}
   *
   * @return the error value
   */
  @Override
  public E unwrapErr() {
    return error;
  }

  /**
   * {@inheritDoc}
   *
   * @return a new {@link Err} carrying the original error
   */
  @Override
  public <U> Result<U, E> map(final Function<T, U> fn) {
    return Result.err(error);
  }

  /**
   * {@inheritDoc}
   *
   * @return a new {@link Err} carrying the mapped error
   */
  @Override
  public <F> Result<T, F> mapErr(final Function<E, F> fn) {
    return Result.err(fn.apply(error));
  }

  /**
   * {@inheritDoc}
   *
   * @return a new {@link Err} carrying the original error
   */
  @Override
  public <U> Result<U, E> flatMap(final Function<T, Result<U, E>> fn) {
    return Result.err(error);
  }

  /**
   * {@inheritDoc}
   *
   * @return this result, ignoring {@code action}
   */
  @Override
  public Result<T, E> ifOk(final Consumer<T> action) {
    return this;
  }

  /**
   * {@inheritDoc}
   *
   * @return this result
   */
  @Override
  public Result<T, E> ifErr(final Consumer<E> action) {
    action.accept(error);
    return this;
  }

  /**
   * {@inheritDoc}
   *
   * @return an empty optional
   */
  @Override
  public Optional<T> ok() {
    return Optional.empty();
  }

  /**
   * {@inheritDoc}
   *
   * @return an optional containing the error value
   */
  @Override
  public Optional<E> err() {
    return Optional.of(error);
  }
}
