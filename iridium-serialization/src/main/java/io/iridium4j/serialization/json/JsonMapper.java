package io.iridium4j.serialization.json;

import io.iridium4j.core.component.Component;
import io.iridium4j.serialization.ObjectMapper;
import io.iridium4j.serialization.Serializable;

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
