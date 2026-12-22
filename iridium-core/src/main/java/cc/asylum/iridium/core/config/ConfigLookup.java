package cc.asylum.iridium.core.config;

import cc.asylum.iridium.core.annotation.Internal;

import java.util.ServiceLoader;

/**
 * Minimal configuration lookup SPI for framework modules that do not depend on
 * {@code iridium-config}.
 *
 * <p>Implementations are discovered via {@link ServiceLoader}.
 */
@Internal
public interface ConfigLookup {

  /**
   * Reads a string value, returning the fallback when absent.
   *
   * @param key the configuration key
   * @param fallback the default value
   * @return the resolved string value
   */
  String string(final String key, final String fallback);

  /**
   * Reads an integer value, returning the fallback when absent.
   *
   * @param key the configuration key
   * @param fallback the default value
   * @return the resolved integer value
   */
  int integer(final String key, final int fallback);

  /**
   * Reads a boolean value, returning the fallback when absent.
   *
   * @param key the configuration key
   * @param fallback the default value
   * @return the resolved boolean value
   */
  boolean bool(final String key, final boolean fallback);

  /**
   * Reads a string value using the first discovered {@link ConfigLookup}
   * provider, falling back when none is present.
   *
   * @param key the configuration key
   * @param fallback the default value
   * @return the resolved string value
   */
  static String readString(final String key, final String fallback) {
    return ServiceLoader.load(ConfigLookup.class)
        .findFirst()
        .map(lookup -> lookup.string(key, fallback))
        .orElse(fallback);
  }

  /**
   * Reads an integer value using the first discovered {@link ConfigLookup}
   * provider, falling back when none is present.
   *
   * @param key the configuration key
   * @param fallback the default value
   * @return the resolved integer value
   */
  static int readInt(final String key, final int fallback) {
    return ServiceLoader.load(ConfigLookup.class)
        .findFirst()
        .map(lookup -> lookup.integer(key, fallback))
        .orElse(fallback);
  }

  /**
   * Reads a boolean value using the first discovered {@link ConfigLookup}
   * provider, falling back when none is present.
   *
   * @param key the configuration key
   * @param fallback the default value
   * @return the resolved boolean value
   */
  static boolean readBool(final String key, final boolean fallback) {
    return ServiceLoader.load(ConfigLookup.class)
        .findFirst()
        .map(lookup -> lookup.bool(key, fallback))
        .orElse(fallback);
  }
}
