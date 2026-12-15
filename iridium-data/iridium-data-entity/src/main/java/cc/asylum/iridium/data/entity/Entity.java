package cc.asylum.iridium.data.entity;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a type as a persistent database entity.
 */
@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface Entity {

  /**
   * Returns the logical name of the entity.
   *
   * <p>When empty, the simple name of the annotated type is used.
   *
   * @return the entity name, or an empty string for the default
   */
  String name() default "";
}
