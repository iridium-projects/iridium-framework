package cc.asylum.iridium.data.specification.op;

import cc.asylum.iridium.data.specification.Specification;

/** Static predicate matching {@code IS NULL} without requiring a request parameter. */
public final class IsNull implements Specification<Object> {
  private IsNull() {
  }
}
