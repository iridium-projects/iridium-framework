package io.iridium4j.core.config;

import io.iridium4j.core.annotation.Internal;
import io.iridium4j.core.bean.BeanPool;

import java.util.Map;

/**
 * Prepares configuration before the application starts.
 *
 * <p>Implementations are discovered via {@link java.util.ServiceLoader} and are
 * invoked during bootstrap either globally via {@link #prepare(String[])} or
 * against an isolated {@link BeanPool} via
 * {@link #initialize(BeanPool, String[], Map)}.
 */
@Internal
public interface ConfigInitializer {

  /**
   * Prepares process-wide configuration using the given command-line arguments.
   *
   * @param args the raw application arguments
   */
  void prepare(final String[] args);

  /**
   * Initializes configuration scoped to the supplied {@link BeanPool} using the
   * given command-line arguments and highest-precedence property overrides.
   *
   * <p>The default implementation delegates to {@link #prepare(String[])}.
   *
   * @param pool      the isolated bean pool receiving configuration beans
   * @param args      the raw application arguments
   * @param overrides highest-precedence key/value configuration overrides
   */
  default void initialize(
      final BeanPool pool,
      final String[] args,
      final Map<String, String> overrides
  ) {
    this.prepare(args);
  }
}
