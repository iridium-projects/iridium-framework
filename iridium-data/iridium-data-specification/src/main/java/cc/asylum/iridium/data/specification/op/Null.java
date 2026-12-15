package cc.asylum.iridium.data.specification.op;

import cc.asylum.iridium.data.specification.Specification;

/** Filters for {@code IS NULL} when the boolean parameter is {@code true}, or {@code IS NOT NULL} otherwise. */
public final class Null implements Specification<Object> {
  private Null() {
  }
}
