package io.iridium4j.codegen;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Meta-annotation marking an annotation whose usages should be registered.
 */
@Target(ElementType.ANNOTATION_TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface Register {

  /**
   * Optional explicit bean name, aliasable via {@link AliasFor} on composed
   * stereotypes. When empty, the bean name is derived from the annotated type.
   *
   * @return explicit bean name, or empty string for the default name
   */
  String value() default "";

  /**
   * The suffix appended to generated registrar or metadata names.
   *
   * @return the suffix, empty if unspecified
   */
  String suffix() default "";

  /**
   * Optional subpackage segment under {@code .gen} for generated companion
   * sources produced for types carrying this stereotype.
   *
   * @return generated subpackage name, or empty string if unspecified
   */
  String generatedSubpackage() default "";

  /**
   * Whether concrete classes implementing an interface or extending a
   * superclass annotated with this stereotype should also be registered as
   * beans.
   *
   * @return {@code true} to register concrete subtypes automatically
   */
  boolean inherited() default false;
}
