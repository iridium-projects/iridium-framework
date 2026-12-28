package io.iridium4j.security.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares HTTP security response headers applied to responses returned by the
 * annotated controller, handler method, or composed security stereotype.
 *
 * <p>Empty attribute values inherit from composed annotations or
 * {@link io.iridium4j.security.config.SecurityConfig} defaults.
 */
@Documented
@Target({ ElementType.TYPE, ElementType.METHOD, ElementType.ANNOTATION_TYPE })
@Retention(RetentionPolicy.RUNTIME)
public @interface SecurityHeaders {

  /**
   * Value for the {@code Content-Security-Policy} header.
   *
   * @return the CSP policy, or empty to inherit
   */
  String contentSecurityPolicy() default "";

  /**
   * Value for the {@code X-Frame-Options} header.
   *
   * @return the frame-options directive, or empty to inherit
   */
  String frameOptions() default "";

  /**
   * Value for the {@code X-Content-Type-Options} header.
   *
   * @return the content-type-options directive, or empty to inherit
   */
  String contentTypeOptions() default "";

  /**
   * Value for the {@code Referrer-Policy} header.
   *
   * @return the referrer policy, or empty to inherit
   */
  String referrerPolicy() default "";

  /**
   * Value for the {@code Strict-Transport-Security} header.
   *
   * @return the HSTS directive, or empty to inherit
   */
  String strictTransportSecurity() default "";

  /**
   * Value for the {@code Permissions-Policy} header.
   *
   * @return the permissions policy, or empty to inherit
   */
  String permissionsPolicy() default "";
}
