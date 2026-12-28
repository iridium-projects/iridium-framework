package io.iridium4j.security.model;

import lombok.NonNull;

/**
 * Error raised when an {@link io.iridium4j.security.spi.Authenticator} rejects
 * invalid or expired credentials.
 *
 * @param code    machine-readable error code
 * @param message human-readable error description
 */
public record SecurityError(
  @NonNull String code,
  @NonNull String message
) {

  /**
   * Creates an error with the supplied code and message.
   *
   * @param code    machine-readable error code
   * @param message human-readable description
   * @return the security error
   */
  public static SecurityError of(final String code, final String message) {
    return new SecurityError(code, message);
  }

  /**
   * Creates an invalid-credentials error.
   *
   * @param message human-readable description
   * @return the security error
   */
  public static SecurityError invalidCredentials(final String message) {
    return new SecurityError("invalid_credentials", message);
  }

  /**
   * Creates an expired-token error.
   *
   * @param message human-readable description
   * @return the security error
   */
  public static SecurityError expiredToken(final String message) {
    return new SecurityError("expired_token", message);
  }
}
