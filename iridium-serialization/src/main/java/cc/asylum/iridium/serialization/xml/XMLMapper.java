package cc.asylum.iridium.serialization.xml;

import cc.asylum.iridium.core.component.Component;
import cc.asylum.iridium.serialization.ObjectMapper;
import cc.asylum.iridium.serialization.Serializable;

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
