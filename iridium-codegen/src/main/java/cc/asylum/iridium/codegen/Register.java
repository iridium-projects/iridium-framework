package cc.asylum.iridium.codegen;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Meta-annotation marking an annotation whose usages should be registered.
 */
@Target(ElementType.ANNOTATION_TYPE)
@Retention(RetentionPolicy.CLASS)
public @interface Register {

  /**
   * The suffix appended to generated registrar or metadata names.
   *
   * @return the suffix, empty if unspecified
   */
  String suffix() default "";

  /**
   * Whether concrete classes implementing an interface or extending a
   * superclass annotated with this stereotype should also be registered as
   * beans.
   *
   * @return {@code true} to register concrete subtypes automatically
   */
  boolean inherited() default false;
}
