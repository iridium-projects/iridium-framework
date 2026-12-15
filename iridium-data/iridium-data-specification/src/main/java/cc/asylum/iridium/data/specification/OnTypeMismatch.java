package cc.asylum.iridium.data.specification;

/**
 * Policy governing how a type mismatch between an incoming request parameter
 * value and the target entity property type is handled.
 *
 * @see cc.asylum.iridium.data.specification.annotation.Spec#onTypeMismatch()
 */
public enum OnTypeMismatch {

  /** Throw an exception when a parameter value cannot be converted. */
  EXCEPTION,

  /** Produce a predicate that matches no records when conversion fails. */
  EMPTY_RESULT,

  /** Ignore the mismatched predicate (or individual mismatched values). */
  IGNORE,

  /** Delegate to the resolver's configured default policy. */
  DEFAULT
}
