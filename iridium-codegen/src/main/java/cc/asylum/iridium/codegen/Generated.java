package cc.asylum.iridium.codegen;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a type, field or method as generated code.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ ElementType.FIELD, ElementType.METHOD, ElementType.TYPE })
public @interface Generated {

  /**
   * The tool or author that generated the element.
   *
   * @return the author text, empty if unspecified
   */
  String author() default "";

  /**
   * The generation date.
   *
   * @return the date text, empty if unspecified
   */
  String date() default "";
}
