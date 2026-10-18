package cc.asylum.iridium.core.result;

import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

public record Ok<T, E>(T value) implements Result<T, E> {

  public Ok {
    if (value == null) {
      throw new IllegalArgumentException("Ok value must not be null");
    }
  }

  @Override
  public boolean isOk() {
    return true;
  }

  @Override
  public T unwrap() {
    return value;
  }

  @Override
  public T unwrapOr(final T defaultValue) {
    return value;
  }

  @Override
  public T unwrapOrElse(final Function<E, T> fn) {
    return value;
  }

  @Override
  public E unwrapErr() {
    throw new NoSuchElementException("Called unwrapErr() on Ok: " + value);
  }

  @Override
  public <U> Result<U, E> map(final Function<T, U> fn) {
    return Result.ok(fn.apply(value));
  }

  @Override
  public <F> Result<T, F> mapErr(final Function<E, F> fn) {
    return Result.ok(value);
  }

  @Override
  public <U> Result<U, E> flatMap(final Function<T, Result<U, E>> fn) {
    return fn.apply(value);
  }

  @Override
  public Result<T, E> ifOk(final Consumer<T> action) {
    action.accept(value);
    return this;
  }

  @Override
  public Result<T, E> ifErr(final Consumer<E> action) {
    return this;
  }

  @Override
  public Optional<T> ok() {
    return Optional.of(value);
  }

  @Override
  public Optional<E> err() {
    return Optional.empty();
  }
}
