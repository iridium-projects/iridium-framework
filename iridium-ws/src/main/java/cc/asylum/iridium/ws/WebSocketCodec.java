package cc.asylum.iridium.ws;

import cc.asylum.iridium.core.result.Result;

/**
 * Encodes and decodes WebSocket message payloads for a named wire protocol.
 *
 * <p>Implementations are discovered with {@link java.util.ServiceLoader} and
 * identified by their subprotocol id.
 */
public interface WebSocketCodec {

  /**
   * Returns the codec identifier negotiated as the WebSocket subprotocol.
   *
   * @return the codec id, such as {@code json}
   */
  String id();

  /**
   * Encodes a message to its wire form.
   *
   * @param message the message to encode
   * @return the encoded text, or a failure describing the encoding error
   */
  Result<String, Exception> encode(final Object message);

  /**
   * Decodes a wire payload to the requested type.
   *
   * @param payload the encoded text
   * @param type the target type
   * @param <T> the target type
   * @return the decoded value, or a failure describing the decoding error
   */
  <T> Result<T, Exception> decode(final String payload, final Class<T> type);
}
