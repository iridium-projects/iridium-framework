package io.iridium4j.security.spi;

/**
 * Type-safe role contract implemented by application-defined {@code enum}
 * types.
 *
 * <p>Java {@code enum} types satisfy {@link #name()} automatically. Override
 * {@link #externalName()} when the external identity provider claim name
 * (for example a Keycloak realm or client role) differs from the enum constant
 * name.
 */
public interface Role {

  /**
   * Returns the canonical enum constant name.
   *
   * @return the role name
   */
  String name();

  /**
   * Returns the external claim or identity-provider identifier for this role,
   * defaulting to {@link #name()}.
   *
   * @return the external role identifier
   */
  default String externalName() {
    return this.name();
  }
}
