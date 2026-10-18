package cc.asylum.iridium.core.result;

import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

public record Err<T, E>(E error) implements Result<T, E> {

  public Err {
    if (error == null) {
      throw new IllegalArgumentException("Err value must not be null");
    }
  }

  @Override
  public boolean isOk() {
    return false;
  }

  @Override
  public T unwrap() {
    throw new NoSuchElementException("Called unwrap() on Err: " + error);
  }

  @Override
  public T unwrapOr(final T defaultValue) {
    return defaultValue;
  }

  @Override
  public T unwrapOrElse(final Function<E, T> fn) {
    return fn.apply(error);
  }

  @Override
  public E unwrapErr() {
    return error;
  }

  @Override
  public <U> Result<U, E> map(final Function<T, U> fn) {
    return Result.err(error);
  }

  @Override
  public <F> Result<T, F> mapErr(final Function<E, F> fn) {
    return Result.err(fn.apply(error));
  }

  @Override
  public <U> Result<U, E> flatMap(final Function<T, Result<U, E>> fn) {
    return Result.err(error);
  }

  @Override
  public Result<T, E> ifOk(final Consumer<T> action) {
    return this;
  }

  @Override
  public Result<T, E> ifErr(final Consumer<E> action) {
    action.accept(error);
    return this;
  }

  @Override
  public Optional<T> ok() {
    return Optional.empty();
  }

  @Override
  public Optional<E> err() {
    return Optional.of(error);
  }
}
