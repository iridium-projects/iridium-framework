package cc.asylum.iridium.data.entity;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Specifies the database column mapping for a field, accessor method, or record
 * component of an {@link Entity}.
 */
@Documented
@Target({
  ElementType.FIELD,
  ElementType.METHOD,
  ElementType.RECORD_COMPONENT
})
@Retention(RetentionPolicy.RUNTIME)
public @interface Column {

  /**
   * Returns the name of the database column.
   *
   * <p>When empty, the column name is derived from the property name using the
   * configured naming strategy.
   *
   * @return the column name, or an empty string for the default
   */
  String name() default "";

  /**
   * Returns whether the column allows {@code NULL} values.
   *
   * @return {@code true} if the column is nullable
   */
  boolean nullable() default true;

  /**
   * Returns whether the column has a uniqueness constraint.
   *
   * @return {@code true} if the column values must be unique
   */
  boolean unique() default false;

  /**
   * Returns whether the column is included in SQL {@code INSERT} statements.
   *
   * @return {@code true} if the column is insertable
   */
  boolean insertable() default true;

  /**
   * Returns whether the column is included in SQL {@code UPDATE} statements.
   *
   * @return {@code true} if the column is updatable
   */
  boolean updatable() default true;

  /**
   * Returns the maximum column length for string-valued columns.
   *
   * @return the maximum length
   */
  int length() default 255;

  /**
   * Returns the precision for decimal columns, or {@code 0} when unspecified.
   *
   * @return the decimal precision
   */
  int precision() default 0;

  /**
   * Returns the scale for decimal columns, or {@code 0} when unspecified.
   *
   * @return the decimal scale
   */
  int scale() default 0;

  /**
   * Returns an optional raw SQL column definition fragment used when generating DDL.
   *
   * @return the SQL column definition, or an empty string for the default
   */
  String definition() default "";
}
