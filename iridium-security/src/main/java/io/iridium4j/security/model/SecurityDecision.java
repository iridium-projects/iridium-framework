package io.iridium4j.security.model;

import lombok.NonNull;

/**
 * Result of evaluating an {@link io.iridium4j.security.spi.AccessPolicy} or
 * security rule.
 */
public sealed interface SecurityDecision permits SecurityDecision.Allow, SecurityDecision.Deny {

  /**
   * Returns the singleton allow decision.
   *
   * @return an allow decision
   */
  static SecurityDecision allow() {
    return Allow.INSTANCE;
  }

  /**
   * Creates a {@code 401 Unauthorized} denial decision.
   *
   * @param reason human-readable denial reason
   * @return the denial decision
   */
  static SecurityDecision unauthorized(final String reason) {
    return new Deny(401, reason);
  }

  /**
   * Creates a {@code 403 Forbidden} denial decision.
   *
   * @param reason human-readable denial reason
   * @return the denial decision
   */
  static SecurityDecision forbidden(final String reason) {
    return new Deny(403, reason);
  }

  /**
   * Creates a denial decision with a custom HTTP status code.
   *
   * @param status HTTP status code (typically {@code 401} or {@code 403})
   * @param reason human-readable denial reason
   * @return the denial decision
   */
  static SecurityDecision deny(final int status, final String reason) {
    return new Deny(status, reason);
  }

  /**
   * Reports whether access is allowed.
   *
   * @return {@code true} for {@link Allow}, {@code false} for {@link Deny}
   */
  default boolean allowed() {
    return this instanceof Allow;
  }

  /**
   * Decision permitting request execution.
   */
  final class Allow implements SecurityDecision {
    private static final Allow INSTANCE = new Allow();

    private Allow() {
    }
  }

  /**
   * Decision denying request execution with an HTTP status and reason.
   *
   * @param status HTTP status code
   * @param reason human-readable denial reason
   */
  record Deny(int status, @NonNull String reason) implements SecurityDecision {
  }
}
