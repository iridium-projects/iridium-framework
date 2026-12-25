package io.iridium4j.data.specification.op;

import io.iridium4j.data.specification.Specification;

/** Matches temporal attributes strictly in the past relative to the current database timestamp. */
public final class InThePast implements Specification<Object> {
  private InThePast() {
  }
}
