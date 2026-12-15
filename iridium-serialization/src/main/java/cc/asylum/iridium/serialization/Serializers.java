package cc.asylum.iridium.serialization;

import cc.asylum.iridium.serialization.json.JsonMapper;
import cc.asylum.iridium.serialization.xml.XMLMapper;

import java.util.ServiceLoader;

/**
 * Entry point for obtaining the available {@link ObjectMapper} implementations.
 * Mappers are discovered through {@link ServiceLoader} and cached.
 */
public final class Serializers {

  private Serializers() {
  }

  private static final class Json {
    private static final JsonMapper INSTANCE = load(JsonMapper.class);
  }

  private static final class Xml {
    private static final XMLMapper INSTANCE = load(XMLMapper.class);
  }

  /**
   * Returns the JSON mapper.
   *
   * @return the discovered {@link JsonMapper}
   * @throws IllegalStateException if no JSON mapper is on the classpath
   */
  public static JsonMapper json() {
    return Json.INSTANCE;
  }

  /**
   * Returns the XML mapper.
   *
   * @return the discovered {@link XMLMapper}
   * @throws IllegalStateException if no XML mapper is on the classpath
   */
  public static XMLMapper xml() {
    return Xml.INSTANCE;
  }

  private static <T> T load(final Class<T> type) {
    return ServiceLoader.load(type)
      .findFirst()
      .orElseThrow(() -> new IllegalStateException(
        "No " + type.getSimpleName()
          + " implementation on classpath; add the matching iridium format component"
      ));
  }
}
