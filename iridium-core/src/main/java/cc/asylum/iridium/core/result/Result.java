package cc.asylum.iridium.core.result;

import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

public sealed interface Result<T, E> permits Ok, Err {

  static <T, E> Result<T, E> ok(final T value) {
    return new Ok<>(value);
  }

  static <T, E> Result<T, E> err(final E error) {
    return new Err<>(error);
  }

  boolean isOk();

  default boolean isErr() {
    return !isOk();
  }

  T unwrap();

  T unwrapOr(final T defaultValue);

  T unwrapOrElse(final Function<E, T> fn);

  E unwrapErr();

  <U> Result<U, E> map(final Function<T, U> fn);

  <F> Result<T, F> mapErr(final Function<E, F> fn);

  <U> Result<U, E> flatMap(final Function<T, Result<U, E>> fn);

  Result<T, E> ifOk(final Consumer<T> action);

  Result<T, E> ifErr(final Consumer<E> action);

  Optional<T> ok();

  Optional<E> err();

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
