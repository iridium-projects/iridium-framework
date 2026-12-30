package io.iridium4j.codegen.code;

import io.iridium4j.forgery.expr.Expr;

/**
 * Contract for compile-time metadata values that can reify themselves into a
 * Forgery {@link Expr} reconstructing an equivalent runtime value.
 */
@FunctionalInterface
public interface Reifiable {

  /**
   * Produces a Forgery expression that constructs this value in generated code.
   *
   * @return the reified expression
   */
  Expr toExpr();
}
