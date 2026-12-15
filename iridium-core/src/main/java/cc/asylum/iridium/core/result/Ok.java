package cc.asylum.iridium.core.result;

import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * A successful {@link Result} holding a value.
 *
 * @param value the success value, never {@code null}
 * @param <T> the success value type
 * @param <E> the error value type
 */
public record Ok<T, E>(T value) implements Result<T, E> {

  /**
   * Creates a successful result.
   *
   * @throws IllegalArgumentException if {@code value} is {@code null}
   */
  public Ok {
    if (value == null) {
      throw new IllegalArgumentException("Ok value must not be null");
    }
  }

  /**
   * {@inheritDoc}
   *
   * @return always {@code true}
   */
  @Override
  public boolean isOk() {
    return true;
  }

  /**
   * {@inheritDoc}
   *
   * @return the success value
   */
  @Override
  public T unwrap() {
    return value;
  }

  /**
   * {@inheritDoc}
   *
   * @return the success value, ignoring {@code defaultValue}
   */
  @Override
  public T unwrapOr(final T defaultValue) {
    return value;
  }

  /**
   * {@inheritDoc}
   *
   * @return the success value, ignoring {@code fn}
   */
  @Override
  public T unwrapOrElse(final Function<E, T> fn) {
    return value;
  }

  /**
   * {@inheritDoc}
   *
   * @throws NoSuchElementException always, since this is an {@link Ok}
   */
  @Override
  public E unwrapErr() {
    throw new NoSuchElementException("Called unwrapErr() on Ok: " + value);
  }

  /**
   * {@inheritDoc}
   *
   * @return an {@link Ok} containing the mapped value
   */
  @Override
  public <U> Result<U, E> map(final Function<T, U> fn) {
    return Result.ok(fn.apply(value));
  }

  /**
   * {@inheritDoc}
   *
   * @return this success value, unchanged
   */
  @Override
  public <F> Result<T, F> mapErr(final Function<E, F> fn) {
    return Result.ok(value);
  }

  /**
   * {@inheritDoc}
   *
   * @return the result produced by {@code fn}
   */
  @Override
  public <U> Result<U, E> flatMap(final Function<T, Result<U, E>> fn) {
    return fn.apply(value);
  }

  /**
   * {@inheritDoc}
   *
   * @return this result
   */
  @Override
  public Result<T, E> ifOk(final Consumer<T> action) {
    action.accept(value);
    return this;
  }

  /**
   * {@inheritDoc}
   *
   * @return this result, ignoring {@code action}
   */
  @Override
  public Result<T, E> ifErr(final Consumer<E> action) {
    return this;
  }

  /**
   * {@inheritDoc}
   *
   * @return an optional containing the success value
   */
  @Override
  public Optional<T> ok() {
    return Optional.of(value);
  }

  /**
   * {@inheritDoc}
   *
   * @return an empty optional
   */
  @Override
  public Optional<E> err() {
    return Optional.empty();
  }
}
