package io.iridium4j.serialization;

import java.lang.reflect.Type;
import java.util.Objects;
import java.util.function.Function;

/**
 * A lightweight type token carrying a value type, format, and target factory.
 *
 * @param <T> the value type
 */
public interface SerializationType<T> {

  /**
   * Returns the value type.
   *
   * @return the value class
   */
  Class<T> type();

  /**
   * Returns the full generic {@link Type} represented by this token.
   *
   * <p>Defaults to {@link #type()} for non-parameterized tokens.
   *
   * @return the generic type
   */
  default Type genericType() {
    return this.type();
  }

  /**
   * Returns the serialization format.
   *
   * @return the format
   */
  Serializable.Format format();

  /**
   * Wraps a value in a {@link SerializationTarget}.
   *
   * @param value the value to wrap
   * @return the wrapped target
   */
  SerializationTarget<T> wrap(final T value);

  /**
   * Creates a type token from its parts.
   *
   * @param type    the value class
   * @param format  the serialization format
   * @param wrapper a factory wrapping values into targets
   * @param <T>     the value type
   * @return a new type token
   */
  static <T> SerializationType<T> of(
    final Class<T> type,
    final Serializable.Format format,
    final Function<T, SerializationTarget<T>> wrapper
  ) {
    return of(type, type, format, wrapper);
  }

  /**
   * Creates a type token carrying both a full generic {@link Type} and its
   * erased raw {@link Class}.
   *
   * @param genericType the full generic type
   * @param rawType     the erased raw class
   * @param format      the serialization format
   * @param wrapper     a factory wrapping values into targets
   * @param <T>         the value type
   * @return a new type token
   */
  static <T> SerializationType<T> of(
    final Type genericType,
    final Class<T> rawType,
    final Serializable.Format format,
    final Function<T, SerializationTarget<T>> wrapper
  ) {
    Objects.requireNonNull(genericType, "genericType must not be null");
    Objects.requireNonNull(rawType, "rawType must not be null");
    Objects.requireNonNull(format, "format must not be null");
    Objects.requireNonNull(wrapper, "wrapper must not be null");

    return new SerializationType<>() {

      @Override
      public Class<T> type() {
        return rawType;
      }

      @Override
      public Type genericType() {
        return genericType;
      }

      @Override
      public Serializable.Format format() {
        return format;
      }

      @Override
      public SerializationTarget<T> wrap(final T value) {
        return wrapper.apply(value);
      }
    };
  }
}
