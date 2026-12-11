package cc.asylum.iridium.serialization;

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
  SerializationTarget<T> wrap(T value);

  /**
   * Creates a type token from its parts.
   *
   * @param type the value class
   * @param format the serialization format
   * @param wrapper a factory wrapping values into targets
   * @param <T> the value type
   * @return a new type token
   */
  static <T> SerializationType<T> of(
      final Class<T> type,
      final Serializable.Format format,
      final Function<T, SerializationTarget<T>> wrapper
  ) {
    return new SerializationType<>() {

      @Override
      public Class<T> type() {
        return type;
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
