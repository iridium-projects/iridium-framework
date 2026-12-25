package io.iridium4j.data.specification.op;

import io.iridium4j.data.specification.Specification;

/** Negation of {@link True}, filtering boolean attributes against the inverted boolean parameter. */
public final class False implements Specification<Object> {
  private False() {
  }
}
