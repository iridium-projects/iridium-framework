package io.iridium4j.security.model;

import lombok.NonNull;

import java.util.Optional;

/**
 * Immutable per-request security context holding the optional authenticated
 * {@link SecurityPrincipal}.
 *
 * @param principal the authenticated principal, or empty when anonymous
 */
public record SecurityContext(@NonNull Optional<SecurityPrincipal> principal) {

  private static final SecurityContext ANONYMOUS = new SecurityContext(Optional.empty());

  /**
   * Returns the shared anonymous security context.
   *
   * @return an unauthenticated context
   */
  public static SecurityContext anonymous() {
    return ANONYMOUS;
  }

  /**
   * Creates an authenticated security context for {@code principal}.
   *
   * @param principal the authenticated principal
   * @return the authenticated context
   */
  public static SecurityContext of(final @NonNull SecurityPrincipal principal) {
    return new SecurityContext(Optional.of(principal));
  }

  /**
   * Reports whether this request is authenticated.
   *
   * @return {@code true} when a principal is present
   */
  public boolean authenticated() {
    return this.principal.isPresent();
  }

  /**
   * Returns the authenticated principal or throws if the request is anonymous.
   *
   * @return the authenticated principal
   * @throws IllegalStateException if no principal is present
   */
  public SecurityPrincipal requirePrincipal() {
    return this.principal.orElseThrow(() -> new IllegalStateException("Request is not authenticated"));
  }
}
