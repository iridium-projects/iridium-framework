package io.iridium4j.data.specification.op;

import io.iridium4j.data.specification.Specification;

/** Static predicate matching {@code IS NOT NULL} without requiring a request parameter. */
public final class IsNotNull implements Specification<Object> {
  private IsNotNull() {
  }
}
