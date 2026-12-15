package cc.asylum.iridium.validation;

import cc.asylum.iridium.core.annotation.Internal;

/**
 * Internal SPI for registering generated validators with a {@link
 * ValidatorRegistry}.
 */
@Internal
public interface ValidationRegistrar {

  /**
   * Registers this module's validators.
   *
   * @param registry the registry to populate
   */
  void register(final ValidatorRegistry registry);
}
