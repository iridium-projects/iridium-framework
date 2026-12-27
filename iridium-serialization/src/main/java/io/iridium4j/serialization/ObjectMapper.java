package io.iridium4j.serialization;

import io.iridium4j.core.result.Result;

import java.lang.reflect.Type;

/**
 * Serializes and deserializes values in a specific {@link Serializable.Format}.
 * Implementations are contributed as components such as {@link
 * io.iridium4j.serialization.json.JsonMapper}.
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
   * @param type    the target class
   * @param <T>     the value type
   * @return the deserialized value, or an error
   */
  default <T> Result<T, Exception> deserialize(final byte[] content, final Class<T> type) {
    return this.deserializeBytes(content, type);
  }

  /**
   * Deserializes text into the given generic {@link Type} (such as a
   * {@link java.lang.reflect.ParameterizedType} or
   * {@link java.lang.reflect.GenericArrayType}).
   *
   * @param content the serialized text
   * @param type    the target generic type
   * @param <T>     the value type
   * @return the deserialized value, or an error
   */
  @SuppressWarnings("unchecked")
  default <T> Result<T, Exception> deserialize(final String content, final Type type) {
    final Class<T> rawType = (Class<T>) GenericTypes.rawType(type);
    final SerializationType<T> token = SerializationType.of(
      type,
      rawType,
      this.format(),
      value -> new ValueTarget<>(rawType, value, this.format())
    );

    return this.deserialize(content, token).map(SerializationTarget::value);
  }

  /**
   * Deserializes bytes into the given generic {@link Type}.
   *
   * @param content the serialized bytes
   * @param type    the target generic type
   * @param <T>     the value type
   * @return the deserialized value, or an error
   */
  @SuppressWarnings("unchecked")
  default <T> Result<T, Exception> deserializeBytes(final byte[] content, final Type type) {
    final Class<T> rawType = (Class<T>) GenericTypes.rawType(type);
    final SerializationType<T> token = SerializationType.of(
      type,
      rawType,
      this.format(),
      value -> new ValueTarget<>(rawType, value, this.format())
    );

    return this.deserializeBytes(content, token).map(SerializationTarget::value);
  }

  /**
   * Deserializes UTF-8 bytes into the given generic {@link Type}.
   *
   * @param content the serialized bytes
   * @param type    the target generic type
   * @param <T>     the value type
   * @return the deserialized value, or an error
   */
  default <T> Result<T, Exception> deserialize(final byte[] content, final Type type) {
    return this.deserializeBytes(content, type);
  }
}
