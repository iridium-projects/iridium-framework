package io.iridium4j.security.spi;

import io.iridium4j.security.model.SecurityClaims;

import java.util.Set;

/**
 * Maps raw identity-provider claims (for example JWT or Keycloak token claims)
 * into strongly typed {@link Role} enum constants.
 *
 * @param <R> the application role enum type
 */
public interface RoleMapper<R extends Enum<R> & Role> {

  /**
   * Resolves the application roles granted by the supplied claims.
   *
   * @param claims the parsed authentication claims
   * @return the resolved role set (never {@code null})
   */
  Set<R> map(final SecurityClaims claims);
}
