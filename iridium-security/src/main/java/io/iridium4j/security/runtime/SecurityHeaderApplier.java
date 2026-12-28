package io.iridium4j.security.runtime;

import io.iridium4j.core.component.Component;
import io.iridium4j.core.util.StringUtils;
import io.iridium4j.security.config.SecurityConfig;
import io.iridium4j.security.model.SecurityHeaderSpec;
import io.iridium4j.web.response.Response;
import lombok.NonNull;

/**
 * Applies configured baseline HTTP security headers and route-level
 * {@link io.iridium4j.security.annotation.SecurityHeaders} overrides to
 * outgoing responses.
 */
@Component
public final class SecurityHeaderApplier {

  private static final String HEADER_CSP = "Content-Security-Policy";
  private static final String HEADER_FRAME_OPTIONS = "X-Frame-Options";
  private static final String HEADER_CONTENT_TYPE_OPTIONS = "X-Content-Type-Options";
  private static final String HEADER_REFERRER_POLICY = "Referrer-Policy";
  private static final String HEADER_HSTS = "Strict-Transport-Security";
  private static final String HEADER_PERMISSIONS_POLICY = "Permissions-Policy";

  private final SecurityConfig config;

  /**
   * Creates the applier with injected security configuration.
   *
   * @param config the security configuration
   */
  public SecurityHeaderApplier(final @NonNull SecurityConfig config) {
    this.config = config;
  }

  /**
   * Applies baseline headers from {@link SecurityConfig} (when enabled and not
   * already present on {@code response}) followed by any explicit overrides
   * from {@code spec}.
   *
   * @param response the outgoing HTTP response
   * @param spec     explicit route/controller header overrides
   * @return the response with security headers applied
   */
  public Response<?> apply(final Response<?> response, final SecurityHeaderSpec spec) {
    if (response == null) {
      return null;
    }

    Response<?> result = response;
    if (this.config.defaultHeaders()) {
      result = this.applyIfAbsent(result, HEADER_CONTENT_TYPE_OPTIONS, this.config.contentTypeOptions());
      result = this.applyIfAbsent(result, HEADER_FRAME_OPTIONS, this.config.frameOptions());
      result = this.applyIfAbsent(result, HEADER_REFERRER_POLICY, this.config.referrerPolicy());
      result = this.applyIfAbsent(result, HEADER_CSP, this.config.contentSecurityPolicy());
      result = this.applyIfAbsent(result, HEADER_HSTS, this.config.strictTransportSecurity());
      result = this.applyIfAbsent(result, HEADER_PERMISSIONS_POLICY, this.config.permissionsPolicy());
    }

    if (spec == null || spec.isEmpty()) {
      return result;
    }

    result = this.applyOverride(result, HEADER_CSP, spec.contentSecurityPolicy());
    result = this.applyOverride(result, HEADER_FRAME_OPTIONS, spec.frameOptions());
    result = this.applyOverride(result, HEADER_CONTENT_TYPE_OPTIONS, spec.contentTypeOptions());
    result = this.applyOverride(result, HEADER_REFERRER_POLICY, spec.referrerPolicy());
    result = this.applyOverride(result, HEADER_HSTS, spec.strictTransportSecurity());
    result = this.applyOverride(result, HEADER_PERMISSIONS_POLICY, spec.permissionsPolicy());
    return result;
  }

  private Response<?> applyIfAbsent(final Response<?> response, final String name, final String value) {
    if (StringUtils.blank(value) || response.header(name) != null) {
      return response;
    }

    return response.withHeader(name, value.trim());
  }

  private Response<?> applyOverride(final Response<?> response, final String name, final String value) {
    if (StringUtils.blank(value)) {
      return response;
    }

    return response.withHeader(name, value.trim());
  }
}
