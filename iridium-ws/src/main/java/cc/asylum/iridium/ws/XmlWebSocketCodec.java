package cc.asylum.iridium.ws;

import cc.asylum.iridium.serialization.ObjectMapper;
import cc.asylum.iridium.serialization.Serializable;
import cc.asylum.iridium.serialization.Serializers;
import cc.asylum.iridium.ws.codec.MapperWebSocketCodec;

import java.util.function.Supplier;

/**
 * WebSocket codec that serializes messages as XML using the {@code xml}
 * subprotocol id.
 */
public final class XmlWebSocketCodec extends MapperWebSocketCodec {

  /**
   * Creates a codec backed by the framework's default XML serializer.
   */
  public XmlWebSocketCodec() {
    this(Serializers::xml);
  }

  /**
   * Creates a codec backed by the given object mapper.
   *
   * @param mapper the mapper used to serialize and deserialize XML
   */
  public XmlWebSocketCodec(final ObjectMapper mapper) {
    this(() -> mapper);
  }

  private XmlWebSocketCodec(final Supplier<ObjectMapper> mapper) {
    super("xml", Serializable.Format.XML, mapper);
  }
}
