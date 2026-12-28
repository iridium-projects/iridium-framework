package io.iridium4j.security.annotation;

import io.iridium4j.security.spi.AccessPolicy;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Attaches one or more DI-managed {@link AccessPolicy} beans to a controller,
 * handler method, or custom security stereotype annotation.
 *
 * <p>Every referenced policy class must be a concrete registered bean
 * implementing {@link AccessPolicy}. Policies are evaluated in declaration
 * order; the first {@link io.iridium4j.security.model.SecurityDecision.Deny}
 * short-circuits request handling.
 */
@Documented
@Target({ ElementType.TYPE, ElementType.METHOD, ElementType.ANNOTATION_TYPE })
@Retention(RetentionPolicy.RUNTIME)
public @interface SecurityPolicy {

  /**
   * Concrete {@link AccessPolicy} bean types to enforce.
   *
   * @return the policy classes
   */
  Class<? extends AccessPolicy>[] value();
}
