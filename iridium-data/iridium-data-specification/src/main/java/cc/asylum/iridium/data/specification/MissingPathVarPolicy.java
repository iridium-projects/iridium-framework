package cc.asylum.iridium.data.specification;

/**
 * Policy governing how a missing URI path variable referenced by
 * {@link cc.asylum.iridium.data.specification.annotation.Spec#pathVars()} is handled.
 */
public enum MissingPathVarPolicy {

  /** Ignore the specification when the referenced path variable is absent. */
  IGNORE,

  /** Throw an exception when the referenced path variable is absent. */
  EXCEPTION
}
