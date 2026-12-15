package cc.asylum.iridium.data.specification.annotation;

import cc.asylum.iridium.data.specification.JoinType;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares association paths to eagerly fetch-join in the query.
 *
 * <p>May be repeated to specify multiple or multi-level fetch joins.
 */
@Documented
@Repeatable(RepeatedJoinFetch.class)
@Retention(RetentionPolicy.RUNTIME)
@Target({
  ElementType.PARAMETER,
  ElementType.TYPE
})
public @interface JoinFetch {

  /**
   * Returns the association paths to fetch-join.
   *
   * @return the fetch-join paths
   */
  String[] paths();

  /**
   * Returns an optional alias for referencing the fetched association in
   * subsequent {@link JoinFetch} annotations or {@link Spec#path()} expressions.
   *
   * @return the alias, or an empty string when unused
   */
  String alias() default "";

  /**
   * Returns the SQL join strategy to use for the fetch join.
   *
   * @return the join type
   */
  JoinType joinType() default JoinType.LEFT;

  /**
   * Returns whether the query should request distinct results.
   *
   * @return {@code true} to apply distinct filtering
   */
  boolean distinct() default true;
}
