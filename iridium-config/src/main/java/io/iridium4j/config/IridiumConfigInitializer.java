package io.iridium4j.config;

import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.config.ConfigInitializer;
import io.iridium4j.core.util.ClassLoaderUtils;

import java.util.Map;

/**
 * {@link ConfigInitializer} that prepares either the static {@link Config}
 * facade or an isolated {@link Environment} scoped to a {@link BeanPool}.
 */
public final class IridiumConfigInitializer implements ConfigInitializer {

  /**
   * Prepares the process-wide configuration with the application arguments.
   *
   * @param args the command-line arguments
   */
  @Override
  public void prepare(final String[] args) {
    Config.prepare(args);
  }

  /**
   * Loads an isolated {@link Environment} for {@code pool} without mutating
   * static {@link Config} state.
   *
   * @param pool      the isolated bean pool receiving the {@link Environment} bean
   * @param args      the raw application arguments
   * @param overrides highest-precedence key/value configuration overrides
   */
  @Override
  public void initialize(
    final BeanPool pool,
    final String[] args,
    final Map<String, String> overrides
  ) {
    final ClassLoader loader = ClassLoaderUtils.current(IridiumConfigInitializer.class);
    final Environment environment = Environment.load(loader, args, overrides);
    pool.putBuiltIn("environment", environment);
  }
}
