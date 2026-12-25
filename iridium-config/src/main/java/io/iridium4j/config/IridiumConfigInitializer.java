package io.iridium4j.config;

import io.iridium4j.core.config.ConfigInitializer;

/**
 * {@link ConfigInitializer} that prepares the static {@link Config} from the
 * startup arguments.
 */
public final class IridiumConfigInitializer implements ConfigInitializer {

  /**
   * Prepares the configuration with the application arguments.
   *
   * @param args the command-line arguments
   */
  @Override
  public void prepare(final String[] args) {
    Config.prepare(args);
  }
}
