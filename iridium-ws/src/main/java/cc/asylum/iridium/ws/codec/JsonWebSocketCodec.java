package cc.asylum.iridium.ws.codec;

import cc.asylum.iridium.serialization.ObjectMapper;
import cc.asylum.iridium.serialization.Serializable;
import cc.asylum.iridium.serialization.Serializers;

import java.util.function.Supplier;

/**
 * WebSocket codec that serializes messages as JSON using the {@code json}
 * subprotocol id.
 */
public final class JsonWebSocketCodec extends MapperWebSocketCodec {

  /**
   * Creates a codec backed by the framework's default JSON serializer.
   */
  public JsonWebSocketCodec() {
    this(Serializers::json);
  }

  /**
   * Creates a codec backed by the given object mapper.
   *
   * @param mapper the mapper used to serialize and deserialize JSON
   */
  public JsonWebSocketCodec(final ObjectMapper mapper) {
    this(() -> mapper);
  }

  private JsonWebSocketCodec(final Supplier<ObjectMapper> mapper) {
    super("json", Serializable.Format.JSON, mapper);
  }
}
