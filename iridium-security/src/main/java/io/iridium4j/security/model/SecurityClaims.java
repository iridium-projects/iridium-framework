package io.iridium4j.security.model;

import lombok.NonNull;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Immutable set of authentication claims and raw external role strings
 * extracted from an identity token or provider (such as JWT or Keycloak).
 *
 * @param subject  optional subject identifier ({@code sub} claim)
 * @param claims   immutable claim key/value map
 * @param rawRoles raw external role names extracted from the token
 */
public record SecurityClaims(
  String subject,
  @NonNull Map<String, Object> claims,
  @NonNull Set<String> rawRoles
) {

  private static final SecurityClaims EMPTY = new SecurityClaims(null, Map.of(), Set.of());

  /**
   * Copies claim collections to immutable views.
   */
  public SecurityClaims {
    claims = freezeClaims(claims);
    rawRoles = Set.copyOf(rawRoles);
  }

  /**
   * Returns an empty claims instance.
   *
   * @return empty claims
   */
  public static SecurityClaims empty() {
    return EMPTY;
  }

  /**
   * Creates claims with the given subject and raw role names.
   *
   * @param subject  the subject identifier
   * @param rawRoles the raw role names from the identity provider
   * @return the claims instance
   */
  public static SecurityClaims of(final String subject, final Collection<String> rawRoles) {
    return new SecurityClaims(subject, Map.of(), rawRoles == null ? Set.of() : Set.copyOf(rawRoles));
  }

  /**
   * Creates claims with the given subject, claim map, and raw role names.
   *
   * @param subject  the subject identifier
   * @param claims   the claim entries
   * @param rawRoles the raw role names from the identity provider
   * @return the claims instance
   */
  public static SecurityClaims of(
    final String subject,
    final Map<String, Object> claims,
    final Collection<String> rawRoles
  ) {
    return new SecurityClaims(
      subject,
      claims == null ? Map.of() : claims,
      rawRoles == null ? Set.of() : Set.copyOf(rawRoles)
    );
  }

  /**
   * Returns the raw value of a named claim.
   *
   * @param name the claim name
   * @return the claim value, or empty when absent
   */
  public Optional<Object> claim(final String name) {
    return name == null ? Optional.empty() : Optional.ofNullable(this.claims.get(name));
  }

  /**
   * Returns a string claim value when present and of type {@link String}.
   *
   * @param name the claim name
   * @return the string claim value, or empty when absent or non-string
   */
  public Optional<String> stringClaim(final String name) {
    return this.claim(name)
      .filter(String.class::isInstance)
      .map(String.class::cast);
  }

  /**
   * Returns a string-list claim value when present as a collection of strings.
   *
   * @param name the claim name
   * @return immutable list of string values, or empty list when absent
   */
  public List<String> stringListClaim(final String name) {
    final Object value = name == null ? null : this.claims.get(name);
    if (!(value instanceof final Collection<?> items)) {
      return List.of();
    }

    final List<String> result = new ArrayList<>(items.size());
    for (final Object item : items) {
      if (item instanceof final String text) {
        result.add(text);
      }
    }

    return List.copyOf(result);
  }

  private static Map<String, Object> freezeClaims(final Map<String, Object> source) {
    if (source.isEmpty()) {
      return Map.of();
    }

    final Map<String, Object> copy = new LinkedHashMap<>(source.size());
    for (final Map.Entry<String, Object> entry : source.entrySet()) {
      if (entry.getKey() != null && entry.getValue() != null) {
        copy.put(entry.getKey(), entry.getValue());
      }
    }

    return Collections.unmodifiableMap(copy);
  }
}
