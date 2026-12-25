package io.iridium4j.data.specification;

/**
 * Join strategies supported by
 * {@link io.iridium4j.data.specification.annotation.Join} and
 * {@link io.iridium4j.data.specification.annotation.JoinFetch}.
 */
public enum JoinType {

  /** Inner join. */
  INNER,

  /** Left outer join. */
  LEFT,

  /** Right outer join. */
  RIGHT
}
