package io.iridium4j.data.specification.op;

import io.iridium4j.data.specification.Specification;

/** Filters for {@code IS NOT NULL} when the boolean parameter is {@code true}, or {@code IS NULL} otherwise. */
public final class NotNull implements Specification<Object> {
  private NotNull() {
  }
}
