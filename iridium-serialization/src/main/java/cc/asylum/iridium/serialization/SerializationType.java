package cc.asylum.iridium.serialization;

import java.util.function.Function;

public interface SerializationType<T> {

  Class<T> type();

  Serializable.Format format();

  SerializationTarget<T> wrap(T value);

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
