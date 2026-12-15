package cc.asylum.iridium.serialization;

import cc.asylum.iridium.core.result.Result;

import java.nio.charset.StandardCharsets;

/**
 * Serializes and deserializes values in a specific {@link Serializable.Format}.
 * Implementations are contributed as components such as {@link
 * cc.asylum.iridium.serialization.json.JsonMapper}.
 */
public interface ObjectMapper {

  /**
   * Returns the format handled by this mapper.
   *
   * @return the serialization format
   */
  Serializable.Format format();

  /**
   * Serializes a target to a string.
   *
   * @param target the value and type to serialize
   * @param <T> the value type
   * @return the serialized text, or an error
   */
  <T> Result<String, Exception> serialize(final SerializationTarget<T> target);

  /**
   * Serializes a target to bytes.
   *
   * @param target the value and type to serialize
   * @param <T> the value type
   * @return the serialized bytes, or an error
   */
  <T> Result<byte[], Exception> serializeBytes(final SerializationTarget<T> target);

  /**
   * Deserializes text into a typed target.
   *
   * @param content the serialized text
   * @param type the target type token
   * @param <T> the value type
   * @return the deserialized target, or an error
   */
  <T> Result<SerializationTarget<T>, Exception> deserialize(
      final String content,
      final SerializationType<T> type
  );

  /**
   * Deserializes bytes into a typed target.
   *
   * @param content the serialized bytes
   * @param type the target type token
   * @param <T> the value type
   * @return the deserialized target, or an error
   */
  <T> Result<SerializationTarget<T>, Exception> deserializeBytes(
    final byte[] content,
    final SerializationType<T> type
  );

  /**
   * Serializes a value to a string without an explicit type.
   *
   * @param value the value to serialize
   * @return the serialized text, or an error
   */
  default Result<String, Exception> serialize(final Object value) {
    return this.serialize(new ValueTarget<>(Object.class, value, format()));
  }

  /**
   * Serializes a value to bytes without an explicit type.
   *
   * @param value the value to serialize
   * @return the serialized bytes, or an error
   */
  default Result<byte[], Exception> serializeBytes(final Object value) {
    return this.serializeBytes(new ValueTarget<>(Object.class, value, format()));
  }

  /**
   * Deserializes text into the given class.
   *
   * @param content the serialized text
   * @param type the target class
   * @param <T> the value type
   * @return the deserialized value, or an error
   */
  default <T> Result<T, Exception> deserialize(final String content, final Class<T> type) {
    final SerializationType<T> token = SerializationType.of(
        type,
        format(),
        value -> new ValueTarget<>(type, value, format()));

    return this.deserialize(content, token).map(SerializationTarget::value);
  }

  /**
   * Deserializes bytes into the given class.
   *
   * @param content the serialized bytes
   * @param type the target class
   * @param <T> the value type
   * @return the deserialized value, or an error
   */
  default <T> Result<T, Exception> deserializeBytes(final byte[] content, final Class<T> type) {
    final SerializationType<T> token = SerializationType.of(
      type,
      format(),
      value -> new ValueTarget<>(type, value, format()));

    return this.deserializeBytes(content, token).map(SerializationTarget::value);
  }

  /**
   * Deserializes UTF-8 bytes into the given class.
   *
   * @param content the serialized bytes
   * @param type the target class
   * @param <T> the value type
   * @return the deserialized value, or an error
   */
  default <T> Result<T, Exception> deserialize(final byte[] content, final Class<T> type) {
    return this.deserialize(new String(content, StandardCharsets.UTF_8), type);
  }
}
