package io.iridium4j.ws.codec;

import io.iridium4j.core.result.Result;
import io.iridium4j.serialization.ObjectMapper;
import io.iridium4j.serialization.Serializable;
import io.iridium4j.serialization.ValueTarget;
import io.iridium4j.ws.WebSocketCodec;

import java.util.Map;
import java.util.function.Supplier;

/**
 * Base {@link WebSocketCodec} that delegates serialization to an
 * {@link ObjectMapper}.
 *
 * <p>The mapper is obtained from a supplier on each call, allowing it to be
 * resolved lazily; subclasses provide the codec id and format.
 */
public abstract class MapperWebSocketCodec implements WebSocketCodec {

  private final String id;
  private final Serializable.Format format;
  private final Supplier<ObjectMapper> mapper;

  /**
   * Creates a codec that delegates to an object mapper.
   *
   * @param id     the codec's subprotocol id
   * @param format the serialization format passed to the mapper
   * @param mapper supplies the object mapper, resolved lazily per call
   */
  public MapperWebSocketCodec(
    final String id,
    final Serializable.Format format,
    final Supplier<ObjectMapper> mapper
  ) {
    this.id = id;
    this.format = format;
    this.mapper = mapper;
  }

  /**
   * Returns the codec's subprotocol id.
   *
   * @return the id
   */
  @Override
  public String id() {
    return this.id;
  }

  /**
   * Serializes a message using the configured object mapper.
   *
   * @param message the message to encode; must not be {@code null}
   * @return the encoded text, or a failure if encoding fails
   */
  @Override
  @SuppressWarnings({ "rawtypes", "unchecked" })
  public Result<String, Exception> encode(final Object message) {
    if (message == null) {
      return Result.err(new IllegalArgumentException("message must not be null"));
    }

    if (message instanceof Map<?, ?> || message instanceof Iterable<?>) {
      return this.mapper.get().serialize(message);
    }

    return (Result) this.mapper.get().serialize(new ValueTarget(message.getClass(), message, this.format));
  }

  /**
   * Deserializes a payload using the configured object mapper.
   *
   * @param payload the encoded text
   * @param type    the target type
   * @param <T>     the target type
   * @return the decoded value, or a failure if decoding fails
   */
  @Override
  public <T> Result<T, Exception> decode(final String payload, final Class<T> type) {
    return this.mapper.get().deserialize(payload, type);
  }
}
