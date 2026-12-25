package io.iridium4j.data.specification.op;

import io.iridium4j.data.specification.Specification;

/** Filters for {@code IS NULL} when the boolean parameter is {@code true}, or {@code IS NOT NULL} otherwise. */
public final class Null implements Specification<Object> {
  private Null() {
  }
}
