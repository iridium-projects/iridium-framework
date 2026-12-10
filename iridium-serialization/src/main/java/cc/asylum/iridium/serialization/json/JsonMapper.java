package cc.asylum.iridium.serialization.json;

import cc.asylum.iridium.core.component.Component;
import cc.asylum.iridium.serialization.ObjectMapper;
import cc.asylum.iridium.serialization.Serializable;

@Component
public interface JsonMapper extends ObjectMapper {

  @Override
  default Serializable.Format format() {
    return Serializable.Format.JSON;
  }
}
