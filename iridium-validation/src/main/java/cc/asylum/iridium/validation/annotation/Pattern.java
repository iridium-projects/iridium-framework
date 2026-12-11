package cc.asylum.iridium.validation.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Requires the annotated character sequence to match the given regular
 * expression.
 */
@Constraint
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface Pattern {

  /**
   * Returns the regular expression the value must match.
   *
   * @return the regular expression
   */
  String regexp();
}
