package cc.asylum.iridium.validation.processor.check;

import cc.asylum.forgery.expr.Expr;
import cc.asylum.forgery.stmt.Stmt;
import cc.asylum.iridium.codegen.code.Blocks;
import cc.asylum.iridium.codegen.code.Exprs;
import cc.asylum.iridium.core.annotation.Internal;
import cc.asylum.iridium.validation.ConstraintViolation;

/**
 * Helpers for emitting violation-recording statements in generated validators.
 */
@Internal
public final class Violations {

  /**
   * The generated local holding the collected violations list.
   */
  public static final Expr LIST = Exprs.name("violations");

  /**
   * The generated parameter holding the value under validation.
   */
  public static final Expr VALUE = Exprs.name("value");

  private Violations() {
  }

  /**
   * Emits a statement adding a violation.
   *
   * @param path the field path expression
   * @param message the message expression
   * @param rejected the rejected-value expression
   * @return the emitted statement
   */
  public static Stmt add(final Expr path, final Expr message, final Expr rejected) {
    return Blocks.expr(LIST.invoke("add", Exprs.new_(ConstraintViolation.class, path, message, rejected)));
  }

  /**
   * Emits a conditional statement adding a violation when {@code condition}
   * holds.
   *
   * @param condition the violation condition
   * @param field the validated field
   * @param message the violation message
   * @param rejected the rejected-value expression
   * @return the emitted statement
   */
  public static Stmt when(
      final Expr condition,
      final ValidatedField field,
      final String message,
      final Expr rejected
  ) {
    return Blocks.ifThen(condition, add(Expr.lit(field.name()), Expr.lit(message), rejected));
  }
}
