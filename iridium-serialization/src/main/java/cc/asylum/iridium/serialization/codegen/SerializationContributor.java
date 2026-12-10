package cc.asylum.iridium.serialization.codegen;

import cc.asylum.iridium.codegen.Processing;
import cc.asylum.iridium.serialization.Serializable;

import java.util.Set;

public interface SerializationContributor {

  Set<Serializable.Format> formats();

  void contribute(final Processing processing, final SerializationTargetModel target);

  default void finish(final Processing processing) {
  }
}
