package cc.asylum.iridium.core.bean;

import cc.asylum.iridium.core.annotation.Internal;

/**
 * Populates a {@link BeanPool} with beans during initialization.
 *
 * <p>Implementations are discovered through {@link java.util.ServiceLoader} and
 * invoked once per {@link BeanPool#initialize()}.
 */
@Internal
public interface BeanRegistrar {

  /**
   * Registers beans into the given pool.
   *
   * @param pool the pool to populate
   */
  void register(final BeanPool pool);
}
