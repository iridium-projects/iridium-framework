package io.iridium4j.security.model;

import io.iridium4j.core.util.StringUtils;

/**
 * Immutable set of optional HTTP security header directives collected from
 * {@link io.iridium4j.security.annotation.SecurityHeaders} annotations.
 *
 * @param contentSecurityPolicy   {@code Content-Security-Policy} directive, or {@code null}
 * @param frameOptions            {@code X-Frame-Options} directive, or {@code null}
 * @param contentTypeOptions      {@code X-Content-Type-Options} directive, or {@code null}
 * @param referrerPolicy          {@code Referrer-Policy} directive, or {@code null}
 * @param strictTransportSecurity {@code Strict-Transport-Security} directive, or {@code null}
 * @param permissionsPolicy       {@code Permissions-Policy} directive, or {@code null}
 */
public record SecurityHeaderSpec(
  String contentSecurityPolicy,
  String frameOptions,
  String contentTypeOptions,
  String referrerPolicy,
  String strictTransportSecurity,
  String permissionsPolicy
) {

  /**
   * Empty specification with no explicit header overrides.
   */
  public static final SecurityHeaderSpec EMPTY = new SecurityHeaderSpec(null, null, null, null, null, null);

  /**
   * Normalizes blank values to {@code null}.
   */
  public SecurityHeaderSpec {
    contentSecurityPolicy = normalize(contentSecurityPolicy);
    frameOptions = normalize(frameOptions);
    contentTypeOptions = normalize(contentTypeOptions);
    referrerPolicy = normalize(referrerPolicy);
    strictTransportSecurity = normalize(strictTransportSecurity);
    permissionsPolicy = normalize(permissionsPolicy);
  }

  /**
   * Reports whether no explicit header directives are set.
   *
   * @return {@code true} when all fields are {@code null}
   */
  public boolean isEmpty() {
    return this.contentSecurityPolicy == null
      && this.frameOptions == null
      && this.contentTypeOptions == null
      && this.referrerPolicy == null
      && this.strictTransportSecurity == null
      && this.permissionsPolicy == null;
  }

  /**
   * Merges {@code override} on top of this specification, preferring non-null
   * directives from {@code override}.
   *
   * @param override more specific header directives
   * @return the merged specification
   */
  public SecurityHeaderSpec merge(final SecurityHeaderSpec override) {
    if (override == null || override.isEmpty()) {
      return this;
    }
    if (this.isEmpty()) {
      return override;
    }

    return new SecurityHeaderSpec(
      this.pick(override.contentSecurityPolicy, this.contentSecurityPolicy),
      this.pick(override.frameOptions, this.frameOptions),
      this.pick(override.contentTypeOptions, this.contentTypeOptions),
      this.pick(override.referrerPolicy, this.referrerPolicy),
      this.pick(override.strictTransportSecurity, this.strictTransportSecurity),
      this.pick(override.permissionsPolicy, this.permissionsPolicy)
    );
  }

  private static String normalize(final String value) {
    return StringUtils.blank(value) ? null : value.trim();
  }

  private String pick(final String preferred, final String fallback) {
    return preferred != null ? preferred : fallback;
  }
}
