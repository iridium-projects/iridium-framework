package io.iridium4j.security.annotation;

import io.iridium4j.security.model.RoleMatch;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Meta-annotation that turns an application-defined annotation into a
 * compile-time verified, enum-typed role authorization rule.
 *
 * <p>Any annotation marked with {@code @RoleRule} must declare a {@code value()}
 * member returning either an {@code enum} implementing
 * {@link io.iridium4j.security.spi.Role} or an array of such an {@code enum}.
 * Applications may compose further domain stereotype annotations (such as
 * {@code @AdminOnly}) on top of {@code @RoleRule}-annotated annotations.
 */
@Documented
@Target(ElementType.ANNOTATION_TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface RoleRule {

  /**
   * Controls whether the authenticated principal must hold at least one
   * declared role ({@link RoleMatch#ANY}) or every declared role
   * ({@link RoleMatch#ALL}).
   *
   * @return the role-matching mode, defaulting to {@link RoleMatch#ANY}
   */
  RoleMatch match() default RoleMatch.ANY;
}
