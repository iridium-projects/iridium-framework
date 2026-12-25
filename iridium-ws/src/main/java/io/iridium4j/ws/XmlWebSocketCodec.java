package io.iridium4j.ws;

import io.iridium4j.serialization.ObjectMapper;
import io.iridium4j.serialization.Serializable;
import io.iridium4j.serialization.Serializers;
import io.iridium4j.ws.codec.MapperWebSocketCodec;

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
