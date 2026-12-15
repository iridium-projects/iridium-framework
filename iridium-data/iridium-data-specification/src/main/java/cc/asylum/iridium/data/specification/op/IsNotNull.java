package cc.asylum.iridium.data.specification.op;

import cc.asylum.iridium.data.specification.Specification;

/** Static predicate matching {@code IS NOT NULL} without requiring a request parameter. */
public final class IsNotNull implements Specification<Object> {
  private IsNotNull() {
  }
}
