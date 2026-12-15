package cc.asylum.iridium.data.specification;

/**
 * Join strategies supported by
 * {@link cc.asylum.iridium.data.specification.annotation.Join} and
 * {@link cc.asylum.iridium.data.specification.annotation.JoinFetch}.
 */
public enum JoinType {

  /** Inner join. */
  INNER,

  /** Left outer join. */
  LEFT,

  /** Right outer join. */
  RIGHT
}
