package io.iridium4j.security.config;

import io.iridium4j.config.ConfigurationProperties;
import io.iridium4j.config.Default;
import io.iridium4j.validation.annotation.Nullable;

/**
 * Application-wide security settings bound under {@code iridium.security}.
 *
 * @param defaultDeny             when {@code true}, routes without {@code @Public} require authentication
 * @param defaultHeaders          when {@code true}, baseline security headers are added to responses
 * @param contentTypeOptions      default {@code X-Content-Type-Options} header value
 * @param frameOptions            default {@code X-Frame-Options} header value
 * @param referrerPolicy          default {@code Referrer-Policy} header value
 * @param contentSecurityPolicy   optional default {@code Content-Security-Policy} header value
 * @param strictTransportSecurity optional default {@code Strict-Transport-Security} header value
 * @param permissionsPolicy       optional default {@code Permissions-Policy} header value
 */
@ConfigurationProperties("iridium.security")
public record SecurityConfig(
  @Default("false") boolean defaultDeny,
  @Default("true") boolean defaultHeaders,
  @Default("nosniff") String contentTypeOptions,
  @Default("DENY") String frameOptions,
  @Default("no-referrer") String referrerPolicy,
  @Nullable String contentSecurityPolicy,
  @Nullable String strictTransportSecurity,
  @Nullable String permissionsPolicy
) {

  /**
   * Creates a configuration using all built-in defaults.
   *
   * @return default security configuration
   */
  public static SecurityConfig defaults() {
    return new SecurityConfig(
      false,
      true,
      "nosniff",
      "DENY",
      "no-referrer",
      null,
      null,
      null
    );
  }
}
