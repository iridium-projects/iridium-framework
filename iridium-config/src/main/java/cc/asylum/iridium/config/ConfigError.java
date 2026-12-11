package cc.asylum.iridium.config;

/**
 * Error raised while reading a configuration value.
 *
 * @param message human-readable description of the error
 */
public record ConfigError(String message) {

  /**
   * Returns the error message.
   */
  @Override
  public String toString() {
    return message;
  }

  /**
   * Creates an error for a missing required key.
   *
   * @param key the configuration key that is missing
   * @return the error describing the missing key
   */
  public static ConfigError missing(final String key) {
    return new ConfigError("Missing required configuration key '" + key + "'");
  }

  /**
   * Creates an error for an invalid value of a key.
   *
   * @param key the configuration key
   * @param value the rejected value
   * @return the error describing the invalid value
   */
  public static ConfigError invalid(final String key, final String value) {
    return new ConfigError("Invalid value '" + value + "' for configuration key '" + key + "'");
  }

  /**
   * Creates an error from a free-form message.
   *
   * @param message the error message
   * @return the error carrying the message
   */
  public static ConfigError of(final String message) {
    return new ConfigError(message);
  }
}
