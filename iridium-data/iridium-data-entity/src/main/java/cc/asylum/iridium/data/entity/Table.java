package cc.asylum.iridium.data.entity;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Specifies the database table mapped to an {@link Entity}.
 */
@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface Table {

  /**
   * Returns the name of the database table.
   *
   * <p>When empty, the table name is derived from the entity name using the
   * configured naming strategy.
   *
   * @return the table name, or an empty string for the default
   */
  String name() default "";

  /**
   * Returns the database schema containing the table.
   *
   * @return the schema name, or an empty string for the default schema
   */
  String schema() default "";

  /**
   * Returns the database catalog containing the table.
   *
   * @return the catalog name, or an empty string for the default catalog
   */
  String catalog() default "";
}
