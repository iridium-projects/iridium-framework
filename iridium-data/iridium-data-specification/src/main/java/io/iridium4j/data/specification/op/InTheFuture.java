package io.iridium4j.data.specification.op;

import io.iridium4j.data.specification.Specification;

/** Matches temporal attributes strictly in the future relative to the current database timestamp. */
public final class InTheFuture implements Specification<Object> {
  private InTheFuture() {
  }
}
