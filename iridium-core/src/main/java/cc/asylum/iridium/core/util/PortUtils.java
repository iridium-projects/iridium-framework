package cc.asylum.iridium.core.util;

/**
 * Helpers for validating ports.
 */
public final class PortUtils {

  private static final int MIN_PORT = 0;
  private static final int MAX_PORT = 65_535;

  /**
   * Validates whether a port is in the allowed range of ports.
   *
   * @param port port to validate
   */
  public static void validatePort(final int port) {
    if (port < MIN_PORT || port > MAX_PORT) {
      throw new IllegalArgumentException("Port out of range: " + port);
    }
  }
}
