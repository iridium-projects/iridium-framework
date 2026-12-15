package cc.asylum.iridium.data.specification.op;

import cc.asylum.iridium.data.specification.Specification;

/** Matches temporal attributes strictly in the future relative to the current database timestamp. */
public final class InTheFuture implements Specification<Object> {
  private InTheFuture() {
  }
}
