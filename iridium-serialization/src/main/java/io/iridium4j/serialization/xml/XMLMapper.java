package io.iridium4j.serialization.xml;

import io.iridium4j.core.component.Component;
import io.iridium4j.serialization.ObjectMapper;
import io.iridium4j.serialization.Serializable;

/**
 * {@link ObjectMapper} component for XML serialization.
 */
@Component
public interface XMLMapper extends ObjectMapper {

  /**
   * Returns {@link Serializable.Format#XML}.
   *
   * @return the XML format
   */
  @Override
  default Serializable.Format format() {
    return Serializable.Format.XML;
  }
}
