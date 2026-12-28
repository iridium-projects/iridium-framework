package io.iridium4j.security.runtime;

import io.iridium4j.security.spi.Role;

import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Pre-indexed lookup table mapping external identity-provider role names to
 * strongly typed {@link Role} enum constants.
 *
 * <p>Intended for reuse inside {@link io.iridium4j.security.spi.RoleMapper}
 * implementations so external claims (such as JWT or Keycloak roles) resolve
 * via {@code O(1)} lookup against each enum constant's
 * {@link Role#externalName()}.
 *
 * @param <R> the application role enum type
 */
public final class EnumRoleIndex<R extends Enum<R> & Role> {

  private final Class<R> roleType;
  private final Map<String, R> byExternalName;
  private final boolean ignoreCase;

  private EnumRoleIndex(
    final Class<R> roleType,
    final Map<String, R> byExternalName,
    final boolean ignoreCase
  ) {
    this.roleType = roleType;
    this.byExternalName = byExternalName;
    this.ignoreCase = ignoreCase;
  }

  /**
   * Builds a case-sensitive index over all constants of {@code roleType} keyed
   * by {@link Role#externalName()}.
   *
   * @param roleType the role enum class
   * @param <R>      the role enum type
   * @return the indexed role lookup
   * @throws IllegalStateException if two constants declare the same external name
   */
  public static <R extends Enum<R> & Role> EnumRoleIndex<R> of(final Class<R> roleType) {
    return build(roleType, false);
  }

  /**
   * Builds a case-insensitive index over all constants of {@code roleType}
   * keyed by {@link Role#externalName()}.
   *
   * @param roleType the role enum class
   * @param <R>      the role enum type
   * @return the indexed role lookup
   * @throws IllegalStateException if two constants collide ignoring case
   */
  public static <R extends Enum<R> & Role> EnumRoleIndex<R> caseInsensitive(final Class<R> roleType) {
    return build(roleType, true);
  }

  private static <R extends Enum<R> & Role> EnumRoleIndex<R> build(
    final Class<R> roleType,
    final boolean ignoreCase
  ) {
    Objects.requireNonNull(roleType, "roleType must not be null");
    final R[] constants = roleType.getEnumConstants();
    if (constants == null) {
      throw new IllegalArgumentException("Role type must be an enum: " + roleType.getName());
    }

    final Map<String, R> index = new LinkedHashMap<>(constants.length);
    for (final R constant : constants) {
      final String external = constant.externalName();
      if (external == null || external.isBlank()) {
        throw new IllegalStateException(
          "Role constant " + roleType.getSimpleName() + "." + constant.name() + " has a blank externalName()"
        );
      }

      final String key = ignoreCase ? external.toLowerCase(Locale.ROOT) : external;
      final R existing = index.putIfAbsent(key, constant);
      if (existing != null) {
        throw new IllegalStateException(
          "Duplicate external role name '" + external + "' on "
            + roleType.getSimpleName() + "." + existing.name()
            + " and " + roleType.getSimpleName() + "." + constant.name()
        );
      }
    }

    return new EnumRoleIndex<>(roleType, Collections.unmodifiableMap(index), ignoreCase);
  }

  /**
   * Looks up a single external role name.
   *
   * @param externalName the raw external role identifier
   * @return the matching role constant, or empty when unrecognized
   */
  public Optional<R> find(final String externalName) {
    if (externalName == null || externalName.isBlank()) {
      return Optional.empty();
    }

    final String key = this.ignoreCase
      ? externalName.trim().toLowerCase(Locale.ROOT)
      : externalName.trim();
    return Optional.ofNullable(this.byExternalName.get(key));
  }

  /**
   * Maps a collection of raw external role names to an immutable set of
   * recognized {@link Role} enum constants, ignoring unknown external names.
   *
   * @param externalNames the raw role names from an identity token
   * @return immutable set of matched roles
   */
  public Set<R> mapAll(final Collection<String> externalNames) {
    if (externalNames == null || externalNames.isEmpty()) {
      return Set.of();
    }

    final EnumSet<R> matched = EnumSet.noneOf(this.roleType);
    for (final String raw : externalNames) {
      this.find(raw).ifPresent(matched::add);
    }

    return matched.isEmpty() ? Set.of() : Collections.unmodifiableSet(matched);
  }
}
