package io.iridium4j.security.model;

import io.iridium4j.web.response.Response;
import lombok.NonNull;

/**
 * Outcome of enforcing security rules for a request before controller
 * invocation.
 *
 * @param context        the resolved security context
 * @param deniedResponse the denial HTTP response, or {@code null} when allowed
 */
public record SecurityOutcome(
  @NonNull SecurityContext context,
  Response<?> deniedResponse
) {

  /**
   * Creates an allowed outcome carrying the resolved security context.
   *
   * @param context the resolved security context
   * @return an allowed outcome
   */
  public static SecurityOutcome allowed(final SecurityContext context) {
    return new SecurityOutcome(context, null);
  }

  /**
   * Creates a denied outcome carrying the denial HTTP response.
   *
   * @param context  the resolved security context
   * @param response the HTTP response to return to the client
   * @return a denied outcome
   */
  public static SecurityOutcome denied(final SecurityContext context, final @NonNull Response<?> response) {
    return new SecurityOutcome(context, response);
  }

  /**
   * Reports whether request execution is permitted.
   *
   * @return {@code true} when allowed
   */
  public boolean isAllowed() {
    return this.deniedResponse == null;
  }

  /**
   * Reports whether request execution is denied.
   *
   * @return {@code true} when denied
   */
  public boolean isDenied() {
    return this.deniedResponse != null;
  }
}
