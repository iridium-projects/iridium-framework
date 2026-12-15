package cc.asylum.iridium.data.specification.op;

import cc.asylum.iridium.data.specification.Specification;

/** Filters for {@code IS NOT NULL} when the boolean parameter is {@code true}, or {@code IS NULL} otherwise. */
public final class NotNull implements Specification<Object> {
  private NotNull() {
  }
}
