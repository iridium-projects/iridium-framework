package cc.asylum.iridium.data;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a type as a database column and supplies its {@linkplain #name() name}.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.CLASS)
public @interface Column {

  /**
   * Returns the column name.
   *
   * @return the column name
   */
  String name();
}
