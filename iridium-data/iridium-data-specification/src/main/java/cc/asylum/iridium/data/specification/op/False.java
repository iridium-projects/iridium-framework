package cc.asylum.iridium.data.specification.op;

import cc.asylum.iridium.data.specification.Specification;

/** Negation of {@link True}, filtering boolean attributes against the inverted boolean parameter. */
public final class False implements Specification<Object> {
  private False() {
  }
}
