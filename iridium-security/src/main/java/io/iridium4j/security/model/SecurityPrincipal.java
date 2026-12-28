package io.iridium4j.security.model;

import io.iridium4j.security.spi.Role;
import lombok.NonNull;

import java.util.Collection;
import java.util.Set;

/**
 * Immutable authenticated user or service principal carrying strongly typed
 * {@link Role} constants and underlying {@link SecurityClaims}.
 *
 * @param subject     unique principal identifier
 * @param displayName optional human-readable display name
 * @param roles       immutable set of granted {@link Role} enum constants
 * @param claims      raw claims associated with the authentication
 */
public record SecurityPrincipal(
  @NonNull String subject,
  String displayName,
  @NonNull Set<Role> roles,
  @NonNull SecurityClaims claims
) {

  /**
   * Validates the subject and freezes the role set.
   */
  public SecurityPrincipal {
    if (subject.isBlank()) {
      throw new IllegalArgumentException("SecurityPrincipal subject must not be blank");
    }
    roles = Set.copyOf(roles);
  }

  /**
   * Creates a principal with the given subject and typed roles.
   *
   * @param subject the unique subject identifier
   * @param roles   the granted roles
   * @return the principal
   */
  public static SecurityPrincipal of(final String subject, final Set<? extends Role> roles) {
    return new SecurityPrincipal(subject, subject, Set.copyOf(roles), SecurityClaims.empty());
  }

  /**
   * Creates a principal with the given subject, roles, and claims.
   *
   * @param subject the unique subject identifier
   * @param roles   the granted roles
   * @param claims  the underlying claims
   * @return the principal
   */
  public static SecurityPrincipal of(
    final String subject,
    final Set<? extends Role> roles,
    final SecurityClaims claims
  ) {
    return new SecurityPrincipal(subject, subject, Set.copyOf(roles), claims);
  }

  /**
   * Checks whether this principal holds the given role.
   *
   * @param role the role to test
   * @return {@code true} if the role is present
   */
  public boolean hasRole(final Role role) {
    return role != null && this.roles.contains(role);
  }

  /**
   * Checks whether this principal holds at least one role from {@code required}.
   *
   * @param required the candidate roles
   * @return {@code true} if at least one role matches
   */
  public boolean hasAnyRole(final Collection<? extends Role> required) {
    if (required == null || required.isEmpty()) {
      return false;
    }

    for (final Role role : required) {
      if (this.hasRole(role)) {
        return true;
      }
    }

    return false;
  }

  /**
   * Checks whether this principal holds every role in {@code required}.
   *
   * @param required the required roles
   * @return {@code true} if all roles are present
   */
  public boolean hasAllRoles(final Collection<? extends Role> required) {
    if (required == null || required.isEmpty()) {
      return true;
    }

    for (final Role role : required) {
      if (!this.hasRole(role)) {
        return false;
      }
    }

    return true;
  }
}
