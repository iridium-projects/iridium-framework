package io.iridium4j.security.processor;

import io.iridium4j.security.model.RoleMatch;
import io.iridium4j.security.model.SecurityHeaderSpec;

import javax.lang.model.element.TypeElement;
import java.util.List;

/**
 * Compile-time model of security rules collected from direct and composed
 * annotations on a controller, handler method, or stereotype annotation.
 */
final class SecurityRuleSpec {

  private SecurityRuleSpec() {
  }

  /**
   * Compiled representation of a {@link io.iridium4j.security.annotation.RoleRule}
   * usage.
   *
   * @param enumType      the role enum type implementing {@link io.iridium4j.security.spi.Role}
   * @param constantNames the enum constant simple names
   * @param match         the matching mode ({@link RoleMatch#ANY} or {@link RoleMatch#ALL})
   */
  record RoleEntry(TypeElement enumType, List<String> constantNames, RoleMatch match) {
  }

  /**
   * Compiled representation of a {@link io.iridium4j.security.annotation.SecurityPolicy}
   * bean reference.
   *
   * @param policyType the concrete {@link io.iridium4j.security.spi.AccessPolicy} class
   */
  record PolicyEntry(TypeElement policyType) {
  }

  /**
   * Aggregated rules collected from a single declaration or merged from
   * controller and method declarations.
   *
   * @param publicEndpoint whether {@code @Public} applies
   * @param authenticated  whether {@code @Authenticated} applies
   * @param roleEntries    ordered role requirements
   * @param policyEntries  ordered access policy bean references
   * @param headers        merged security header directives
   * @param hasError       whether a compile-time diagnostic was emitted
   */
  record Collected(
    boolean publicEndpoint,
    boolean authenticated,
    List<RoleEntry> roleEntries,
    List<PolicyEntry> policyEntries,
    SecurityHeaderSpec headers,
    boolean hasError
  ) {

    boolean hasAuthRules() {
      return this.authenticated || !this.roleEntries.isEmpty() || !this.policyEntries.isEmpty();
    }
  }
}
