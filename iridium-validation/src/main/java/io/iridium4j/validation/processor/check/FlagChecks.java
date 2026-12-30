package io.iridium4j.validation.processor.check;

import io.iridium4j.codegen.model.MergedAnnotations;
import io.iridium4j.core.annotation.Internal;
import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.forgery.stmt.Stmt;
import io.iridium4j.validation.annotation.AssertFalse;
import io.iridium4j.validation.annotation.AssertTrue;

import javax.lang.model.util.Elements;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Emits checks for {@link AssertTrue} and {@link AssertFalse} (direct or composed).
 */
@Internal
public final class FlagChecks implements ConstraintCheck {

  private final Elements elements;

  /**
   * Creates flag checks without element utilities.
   */
  public FlagChecks() {
    this(null);
  }

  /**
   * Creates flag checks using the given element utilities.
   *
   * @param elements the element utilities (may be {@code null})
   */
  public FlagChecks(final Elements elements) {
    this.elements = elements;
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public List<Stmt> emit(final ValidatedField field, final Map<String, String> patterns) {
    final List<Stmt> statements = new ArrayList<>();
    final MergedAnnotations merged = MergedAnnotations.from(this.elements, field.element());
    final boolean primitive = field.type().getKind().isPrimitive();
    if (merged.isPresent(AssertTrue.class) || field.element().getAnnotation(AssertTrue.class) != null) {
      statements.add(this.flag(field, primitive, true));
    }

    if (merged.isPresent(AssertFalse.class) || field.element().getAnnotation(AssertFalse.class) != null) {
      statements.add(this.flag(field, primitive, false));
    }

    return statements;
  }

  private Stmt flag(final ValidatedField field, final boolean primitive, final boolean expected) {
    final Expr acc = field.accessor();
    final Expr condition = expected ? acc.not() : acc;
    final Expr full = primitive ? condition : acc.eq(Expr.nil()).or(condition);
    return Violations.when(full, field, expected ? "must be true" : "must be false", acc);
  }
}
