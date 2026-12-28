package io.iridium4j.security.model;

/**
 * Matching mode applied to a set of required {@link io.iridium4j.security.spi.Role}
 * constants declared by a {@link io.iridium4j.security.annotation.RoleRule}
 * annotation.
 */
public enum RoleMatch {
  /**
   * Grants access if the principal holds at least one of the required roles.
   */
  ANY,

  /**
   * Grants access only if the principal holds every required role.
   */
  ALL
}
