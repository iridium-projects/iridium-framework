package io.iridium4j.validation.processor.check;

import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.forgery.stmt.Stmt;
import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.codegen.code.Types;
import io.iridium4j.codegen.model.Diagnostics;
import io.iridium4j.codegen.model.MergedAnnotations;
import io.iridium4j.codegen.model.TypeMirrors;
import io.iridium4j.core.annotation.Internal;
import io.iridium4j.validation.annotation.Future;
import io.iridium4j.validation.annotation.Past;

import javax.annotation.processing.Messager;
import javax.lang.model.element.TypeElement;
import javax.lang.model.util.Elements;
import java.util.*;

/**
 * Emits checks for {@link Past} and {@link Future} on {@link java.util.Date}
 * and {@code java.time} values.
 */
@Internal
public final class TemporalChecks implements ConstraintCheck {

  private final javax.lang.model.util.Types types;
  private final Elements elements;
  private final Messager messager;

  /**
   * Creates the check using the given utilities.
   *
   * @param types the type utilities
   * @param elements the element utilities
   * @param messager the diagnostics sink
   */
  public TemporalChecks(final javax.lang.model.util.Types types, final Elements elements, final Messager messager) {
    this.types = types;
    this.elements = elements;
    this.messager = messager;
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public List<Stmt> emit(final ValidatedField field, final Map<String, String> patterns) {
    final List<Stmt> statements = new ArrayList<>();
    final MergedAnnotations merged = MergedAnnotations.from(this.elements, field.element());
    if (merged.isPresent(Past.class) || field.element().getAnnotation(Past.class) != null) {
      statements.add(this.check(field, true));
    }

    if (merged.isPresent(Future.class) || field.element().getAnnotation(Future.class) != null) {
      statements.add(this.check(field, false));
    }

    return statements;
  }

  private Stmt check(final ValidatedField field, final boolean past) {
    final Expr acc = field.accessor();
    final String message = past ? "must be in the past" : "must be in the future";
    if (TypeMirrors.isSame(types, elements, field.type(), Date.class)) {
      return Violations.when(
          acc.ne(Expr.nil()).and(acc.invoke(past ? "before" : "after", Exprs.new_(Date.class)).not()),
          field, message, acc);
    }

    final Optional<TypeElement> temporal = TypeMirrors.asTypeElement(types, field.type());
    if (temporal.isEmpty()) {
      Diagnostics.error(messager, field.element(),
          "@Past/@Future requires a java.util.Date or a java.time type, but found " + field.type());
      return null;
    }

    return Violations.when(
        acc.ne(Expr.nil()).and(acc.invoke(past ? "isBefore" : "isAfter", Exprs.invokeStatic(Types.of(temporal.get().asType()), "now")).not()),
        field, message, acc);
  }
}
