package io.iridium4j.security.model;

import io.iridium4j.security.spi.Role;
import lombok.NonNull;

import java.util.Set;

/**
 * Compiled role authorization requirement produced from a
 * {@link io.iridium4j.security.annotation.RoleRule}-annotated declaration.
 *
 * @param roles the required role enum constants
 * @param match whether any or all roles must be present
 */
public record RoleRequirement(
  @NonNull Set<Role> roles,
  @NonNull RoleMatch match
) {

  /**
   * Validates and freezes the role set.
   */
  public RoleRequirement {
    roles = Set.copyOf(roles);
    if (roles.isEmpty()) {
      throw new IllegalArgumentException("RoleRequirement must contain at least one role");
    }
  }

  /**
   * Creates a role requirement from a matching mode and one or more role
   * constants.
   *
   * @param match the matching mode
   * @param roles the required roles
   * @return the role requirement
   */
  public static RoleRequirement of(final RoleMatch match, final Role... roles) {
    return new RoleRequirement(Set.of(roles), match);
  }

  /**
   * Creates a role requirement matching any of the supplied roles.
   *
   * @param roles the accepted roles
   * @return the role requirement
   */
  public static RoleRequirement any(final Set<? extends Role> roles) {
    return new RoleRequirement(Set.copyOf(roles), RoleMatch.ANY);
  }

  /**
   * Creates a role requirement requiring all supplied roles.
   *
   * @param roles the required roles
   * @return the role requirement
   */
  public static RoleRequirement all(final Set<? extends Role> roles) {
    return new RoleRequirement(Set.copyOf(roles), RoleMatch.ALL);
  }

  /**
   * Evaluates whether {@code principal} satisfies this role requirement.
   *
   * @param principal the authenticated principal
   * @return {@code true} if the principal satisfies the requirement
   */
  public boolean satisfiedBy(final SecurityPrincipal principal) {
    if (principal == null) {
      return false;
    }

    return switch (this.match) {
      case ANY -> principal.hasAnyRole(this.roles);
      case ALL -> principal.hasAllRoles(this.roles);
    };
  }
}
