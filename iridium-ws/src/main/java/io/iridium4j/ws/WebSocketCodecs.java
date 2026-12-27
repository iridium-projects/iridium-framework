package io.iridium4j.ws;

import io.iridium4j.core.annotation.Internal;
import io.iridium4j.ws.codec.JsonWebSocketCodec;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.ServiceLoader;

/**
 * Registry of available {@link WebSocketCodec} implementations.
 *
 * <p>The built-in JSON and XML codecs are always present; additional codecs are
 * discovered with {@link java.util.ServiceLoader}. The registry is immutable
 * after static initialization.
 */
@Internal
public final class WebSocketCodecs {

  /** The id of the codec used when no subprotocol is negotiated. */
  public static final String DEFAULT = "json";
  private static final String PREFIX = "iridium.";

  private WebSocketCodecs() {
  }

  /**
   * Selects a codec from an offered subprotocol header value.
   *
   * @param protocol the negotiated protocol, possibly a comma-separated list;
   *     may be {@code null} or blank
   * @return the matching codec, defaulting to the JSON codec
   */
  public static WebSocketCodec select(final String protocol) {
    return of(id(protocol));
  }

  /**
   * Looks up a codec by its id.
   *
   * @param id the codec id
   * @return the codec
   * @throws IllegalArgumentException if no codec has the given id
   */
  public static WebSocketCodec of(final String id) {
    final WebSocketCodec codec = Registry.CODECS.get(id);
    if (codec == null) {
      throw new IllegalArgumentException("Unknown WebSocket codec '" + id + "'");
    }

    return codec;
  }

  /**
   * Extracts a codec id from an offered subprotocol header value, stripping
   * any {@code "iridium."} prefix and defaulting to {@link #DEFAULT} when null
   * or blank.
   *
   * @param protocol the negotiated protocol value, may be {@code null} or blank
   * @return the resolved codec id
   */
  static String id(final String protocol) {
    if (protocol == null || protocol.isBlank()) {
      return DEFAULT;
    }

    String id = protocol.trim();
    final int comma = id.indexOf(',');
    if (comma >= 0) {
      id = id.substring(0, comma).trim();
    }

    return id.startsWith(PREFIX) ? id.substring(PREFIX.length()) : id;
  }

  private static final class Registry {

    private static final Map<String, WebSocketCodec> CODECS = load();

    private Registry() {
    }

    private static Map<String, WebSocketCodec> load() {
      final Map<String, WebSocketCodec> codecs = new LinkedHashMap<>();
      codecs.put("json", new JsonWebSocketCodec());
      codecs.put("xml", new XmlWebSocketCodec());

      for (final WebSocketCodec codec : ServiceLoader.load(WebSocketCodec.class)) {
        codecs.put(codec.id(), codec);
      }

      return Map.copyOf(codecs);
    }
  }
}
