package cc.asylum.iridium.data.specification.op;

import cc.asylum.iridium.data.specification.Specification;

/** Matches temporal attributes strictly in the past relative to the current database timestamp. */
public final class InThePast implements Specification<Object> {
  private InThePast() {
  }
}
