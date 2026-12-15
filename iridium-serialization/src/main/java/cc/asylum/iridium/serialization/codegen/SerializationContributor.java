package cc.asylum.iridium.serialization.codegen;

import cc.asylum.iridium.codegen.Processing;
import cc.asylum.iridium.serialization.Serializable;

import java.util.Set;

/**
 * SPI for code generators that contribute format-specific serialization code
 * for a {@link Serializable} type.
 */
public interface SerializationContributor {

  /**
   * Returns the formats this contributor handles.
   *
   * @return the supported formats
   */
  Set<Serializable.Format> formats();

  /**
   * Contributes generated code for the given target.
   *
   * @param processing the current processing context
   * @param target the serialization target model
   */
  void contribute(final Processing processing, final SerializationTargetModel target);

  /**
   * Called once after all contributions to flush any deferred output.
   *
   * @param processing the current processing context
   */
  default void finish(final Processing processing) {
  }
}
