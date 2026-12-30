package io.iridium4j.validation.processor.check;

import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.forgery.stmt.Stmt;
import io.iridium4j.codegen.code.Blocks;
import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.codegen.model.MergedAnnotation;
import io.iridium4j.codegen.model.MergedAnnotations;
import io.iridium4j.codegen.model.TypeMirrors;
import io.iridium4j.core.annotation.Internal;
import io.iridium4j.validation.annotation.*;

import javax.lang.model.element.Element;
import javax.lang.model.type.TypeKind;
import javax.lang.model.util.Elements;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Emits checks for numeric constraints such as {@link Min}, {@link Max}, sign,
 * and {@link Digits}.
 */
@Internal
public final class NumericChecks implements ConstraintCheck {

  private final javax.lang.model.util.Types types;
  private final Elements elements;

  /**
   * Creates the check using the given type utilities.
   *
   * @param types    the type utilities
   * @param elements the element utilities
   */
  public NumericChecks(final javax.lang.model.util.Types types, final Elements elements) {
    this.types = types;
    this.elements = elements;
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public List<Stmt> emit(final ValidatedField field, final Map<String, String> patterns) {
    final Element element = field.element();
    final MergedAnnotations merged = MergedAnnotations.from(this.elements, element);
    final Expr acc = field.accessor();
    final List<Stmt> statements = new ArrayList<>();

    final var mergedMin = merged.get(Min.class);
    if (mergedMin.isPresent()) {
      final long val = mergedMin.get().longValue("value");
      statements.add(this.bound(field, acc, "must be >= " + val, "<", val));
    } else {
      final Min min = element.getAnnotation(Min.class);
      if (min != null) {
        statements.add(this.bound(field, acc, "must be >= " + min.value(), "<", min.value()));
      }
    }

    final var mergedMax = merged.get(Max.class);
    if (mergedMax.isPresent()) {
      final long val = mergedMax.get().longValue("value");
      statements.add(this.bound(field, acc, "must be <= " + val, ">", val));
    } else {
      final Max max = element.getAnnotation(Max.class);
      if (max != null) {
        statements.add(this.bound(field, acc, "must be <= " + max.value(), ">", max.value()));
      }
    }

    if (merged.isPresent(Positive.class) || element.getAnnotation(Positive.class) != null) {
      statements.add(this.sign(field, acc, "must be positive", "<=", 0));
    }

    if (merged.isPresent(Negative.class) || element.getAnnotation(Negative.class) != null) {
      statements.add(this.sign(field, acc, "must be negative", ">=", 0));
    }

    if (merged.isPresent(PositiveOrZero.class) || element.getAnnotation(PositiveOrZero.class) != null) {
      statements.add(this.sign(field, acc, "must be positive or zero", "<", 0));
    }

    if (merged.isPresent(NegativeOrZero.class) || element.getAnnotation(NegativeOrZero.class) != null) {
      statements.add(this.sign(field, acc, "must be negative or zero", ">", 0));
    }

    final var mergedDigits = merged.get(Digits.class);
    if (mergedDigits.isPresent()) {
      final MergedAnnotation d = mergedDigits.get();
      statements.add(this.digits(field, acc, d.integer("integer"), d.integer("fraction")));
    } else {
      final Digits digits = element.getAnnotation(Digits.class);
      if (digits != null) {
        statements.add(this.digits(field, acc, digits.integer(), digits.fraction()));
      }
    }

    return statements;
  }

  private Stmt bound(
    final ValidatedField field,
    final Expr acc,
    final String message,
    final String op,
    final long value
  ) {
    final Expr compared = this.compare(field, acc, op, Expr.lit(value));
    final Expr condition = field.type().getKind().isPrimitive() ? compared : acc.ne(Expr.nil()).and(compared);
    return Violations.when(condition, field, message, acc);
  }

  private Expr compare(final ValidatedField field, final Expr acc, final String op, final Expr bound) {
    if (this.same(field, BigDecimal.class) || this.same(field, BigInteger.class)) {
      final Class<?> type = this.same(field, BigDecimal.class) ? BigDecimal.class : BigInteger.class;
      return this.binary(acc.invoke("compareTo", Exprs.invokeStatic(type, "valueOf", bound)), op, Expr.lit(0));
    }
    if (this.isFloatingPoint(field)) {
      return this.negatedFloatingComparison(acc, op, bound);
    }
    return this.binary(acc, op, bound);
  }

  private Stmt sign(
    final ValidatedField field,
    final Expr acc,
    final String message,
    final String op,
    final int bound
  ) {
    final Expr probe = this.same(field, BigDecimal.class) || this.same(field, BigInteger.class) ? acc.invoke("signum") : acc;
    final Expr condition = this.isFloatingPoint(field)
      ? this.negatedFloatingComparison(probe, op, Expr.lit(bound))
      : this.binary(probe, op, Expr.lit(bound));
    final Expr full = field.type().getKind().isPrimitive() ? condition : acc.ne(Expr.nil()).and(condition);
    return Violations.when(full, field, message, acc);
  }

  private Stmt digits(final ValidatedField field, final Expr acc, final int integerMax, final int fractionMax) {
    final String message = "numeric value out of bounds (<" + integerMax + " digits>.<" + fractionMax + " digits>)";
    final Expr decimal = this.decimalExpr(field, acc);
    final Expr d = Exprs.name("d");
    final Expr integerDigits = d.invoke("precision").cast(long.class).minus(d.invoke("scale").cast(long.class));
    final Expr outOfBounds = integerDigits.gt(Expr.lit((long) integerMax))
      .or(d.invoke("scale").gt(Expr.lit(fractionMax)));

    final Stmt check;
    if (this.isFloatingPoint(field)) {
      final Class<?> box = this.isFloat(field) ? Float.class : Double.class;
      final Expr finiteVar = Exprs.name("finite");
      check = Blocks.block(
        Blocks.declare(boolean.class, "finite", Exprs.invokeStatic(box, "isFinite", acc)),
        Violations.when(finiteVar.not(), field, message, acc),
        Blocks.ifThen(
          finiteVar,
          Blocks.declare(BigDecimal.class, "d", decimal),
          Violations.when(outOfBounds, field, message, acc)
        )
      );
    } else {
      check = Blocks.block(
        Blocks.declare(BigDecimal.class, "d", decimal),
        Violations.when(outOfBounds, field, message, acc)
      );
    }

    return field.type().getKind().isPrimitive() ? check : Blocks.ifThen(acc.ne(Expr.nil()), check);
  }

  private Expr decimalExpr(final ValidatedField field, final Expr acc) {
    if (this.same(field, BigDecimal.class)) {
      return acc;
    }
    if (this.same(field, BigInteger.class)) {
      return Exprs.new_(BigDecimal.class, acc);
    }
    return Exprs.new_(BigDecimal.class, Exprs.invokeStatic(String.class, "valueOf", acc));
  }

  private Expr negatedFloatingComparison(final Expr probe, final String op, final Expr bound) {
    return switch (op) {
      case "<" -> probe.ge(bound).not();
      case ">" -> probe.le(bound).not();
      case "<=" -> probe.gt(bound).not();
      case ">=" -> probe.lt(bound).not();
      default -> this.binary(probe, op, bound);
    };
  }

  private boolean isFloatingPoint(final ValidatedField field) {
    return this.isFloat(field) || this.isDouble(field);
  }

  private boolean isFloat(final ValidatedField field) {
    return field.type().getKind() == TypeKind.FLOAT
      || this.same(field, Float.class)
      || Float.class.getCanonicalName().equals(TypeMirrors.qualified(this.types, field.type()));
  }

  private boolean isDouble(final ValidatedField field) {
    return field.type().getKind() == TypeKind.DOUBLE
      || this.same(field, Double.class)
      || Double.class.getCanonicalName().equals(TypeMirrors.qualified(this.types, field.type()));
  }

  private Expr binary(final Expr left, final String op, final Expr right) {
    return switch (op) {
      case "<" -> left.lt(right);
      case ">" -> left.gt(right);
      case "<=" -> left.le(right);
      case ">=" -> left.ge(right);
      case "==" -> left.eq(right);
      case "!=" -> left.ne(right);
      default -> throw new IllegalArgumentException(op);
    };
  }

  private boolean same(final ValidatedField field, final Class<?> target) {
    return TypeMirrors.isSame(this.types, this.elements, field.type(), target);
  }
}
