package io.iridium4j.serialization;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a type for generation of serialization targets in the selected
 * {@link Format formats}.
 */
@Target({ ElementType.TYPE, ElementType.ANNOTATION_TYPE })
@Retention(RetentionPolicy.CLASS)
public @interface Serializable {

  /**
   * Returns the formats to generate.
   *
   * @return the selected formats, defaulting to {@link Format#JSON}
   */
  Format[] value() default Format.JSON;

  /**
   * Supported serialization formats.
   */
  enum Format {
    /**
     * JSON format.
     */
    JSON,
    /**
     * XML format.
     */
    XML,
  }
}
