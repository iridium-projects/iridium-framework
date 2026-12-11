package cc.asylum.iridium.serialization.json;

import cc.asylum.iridium.core.component.Component;
import cc.asylum.iridium.serialization.ObjectMapper;
import cc.asylum.iridium.serialization.Serializable;

/**
 * {@link ObjectMapper} component for JSON serialization.
 */
@Component
public interface JsonMapper extends ObjectMapper {

  /**
   * Returns {@link Serializable.Format#JSON}.
   *
   * @return the JSON format
   */
  @Override
  default Serializable.Format format() {
    return Serializable.Format.JSON;
  }
}
