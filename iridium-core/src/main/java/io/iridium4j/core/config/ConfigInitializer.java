package io.iridium4j.core.config;

import io.iridium4j.core.annotation.Internal;

/**
 * Prepares configuration before the application starts.
 *
 * <p>Implementations are discovered via {@link java.util.ServiceLoader} and are
 * invoked once with the raw command-line arguments.
 */
@Internal
public interface ConfigInitializer {

  /**
   * Prepares configuration using the given command-line arguments.
   *
   * @param args the raw application arguments
   */
  void prepare(final String[] args);
}
