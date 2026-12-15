package cc.asylum.iridium.data.specification.annotation;

import cc.asylum.iridium.data.specification.JoinType;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares a join on an association {@link #path()}, exposing the joined target
 * under {@link #alias()} for use in {@link Spec#path()} expressions.
 *
 * <p>May be repeated to declare multiple or multi-level joins.
 */
@Documented
@Repeatable(RepeatedJoin.class)
@Retention(RetentionPolicy.RUNTIME)
@Target({
  ElementType.PARAMETER,
  ElementType.TYPE
})
public @interface Join {

  /**
   * Returns the association property path to join on (for example, {@code "orders"}
   * or {@code "o.tags"}).
   *
   * @return the join path
   */
  String path();

  /**
   * Returns the alias under which the joined association is referenced in
   * subsequent joins or {@link Spec#path()} expressions.
   *
   * @return the join alias
   */
  String alias();

  /**
   * Returns whether the query should request distinct results.
   *
   * @return {@code true} to apply distinct filtering
   */
  boolean distinct() default true;

  /**
   * Returns the SQL join strategy to use.
   *
   * @return the join type
   */
  JoinType type() default JoinType.LEFT;
}
