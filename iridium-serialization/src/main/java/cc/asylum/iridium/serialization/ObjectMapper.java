package cc.asylum.iridium.serialization;

import cc.asylum.iridium.core.result.Result;

import java.nio.charset.StandardCharsets;

public interface ObjectMapper {

  Serializable.Format format();

  <T> Result<String, Exception> serialize(final SerializationTarget<T> target);

  <T> Result<byte[], Exception> serializeBytes(final SerializationTarget<T> target);

  <T> Result<SerializationTarget<T>, Exception> deserialize(
      final String content,
      final SerializationType<T> type
  );

  <T> Result<SerializationTarget<T>, Exception> deserializeBytes(
    final byte[] content,
    final SerializationType<T> type
  );

  default Result<String, Exception> serialize(final Object value) {
    return this.serialize(new ValueTarget<>(Object.class, value, format()));
  }

  default Result<byte[], Exception> serializeBytes(final Object value) {
    return this.serializeBytes(new ValueTarget<>(Object.class, value, format()));
  }

  default <T> Result<T, Exception> deserialize(final String content, final Class<T> type) {
    final SerializationType<T> token = SerializationType.of(
        type,
        format(),
        value -> new ValueTarget<>(type, value, format()));

    return this.deserialize(content, token).map(SerializationTarget::value);
  }

  default <T> Result<T, Exception> deserializeBytes(final byte[] content, final Class<T> type) {
    final SerializationType<T> token = SerializationType.of(
      type,
      format(),
      value -> new ValueTarget<>(type, value, format()));

    return this.deserializeBytes(content, token).map(SerializationTarget::value);
  }

  default <T> Result<T, Exception> deserialize(final byte[] content, final Class<T> type) {
    return this.deserialize(new String(content, StandardCharsets.UTF_8), type);
  }
}
