package cc.asylum.iridium.log;

import cc.asylum.iridium.core.component.Component;

/**
 * Applies {@link LogConfig} to Log4j 2 when the bean pool initializes.
 */
@Component
public final class LogConfigurer {

  /**
   * Creates the configurer and applies the configured log levels.
   *
   * @param config the bound logging configuration
   */
  public LogConfigurer(final LogConfig config) {
    LogLevels.apply(config.root(), config.level());
  }
}
