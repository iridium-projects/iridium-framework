package cc.asylum.iridium.web.serialization;

import cc.asylum.iridium.serialization.json.JsonMapper;
import cc.asylum.iridium.serialization.xml.XMLMapper;

import java.util.ServiceLoader;

public final class Serializers {

  private static volatile JsonMapper json;
  private static volatile XMLMapper xml;

  private Serializers() {
  }

  public static JsonMapper json() {
    if (json == null) {
      json = load(JsonMapper.class);
    }

    return json;
  }

  public static XMLMapper xml() {
    if (xml == null) {
      xml = load(XMLMapper.class);
    }

    return xml;
  }

  private static <T> T load(final Class<T> type) {
    return ServiceLoader.load(type)
        .findFirst()
        .orElseThrow(() -> new IllegalStateException(
            "No " + type.getSimpleName()
                + " implementation on classpath; add the matching iridium format component"));
  }
}
