package cc.asylum.iridium.serialization.xml;

import cc.asylum.iridium.core.component.Component;
import cc.asylum.iridium.serialization.ObjectMapper;
import cc.asylum.iridium.serialization.Serializable;

@Component
public interface XMLMapper extends ObjectMapper {

  @Override
  default Serializable.Format format() {
    return Serializable.Format.XML;
  }
}
