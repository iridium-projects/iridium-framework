package io.iridium4j.validation.processor.check;

import io.iridium4j.codegen.code.Blocks;
import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.codegen.model.MergedAnnotation;
import io.iridium4j.codegen.model.MergedAnnotations;
import io.iridium4j.codegen.model.TypeMirrors;
import io.iridium4j.core.annotation.Internal;
import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.forgery.stmt.Stmt;
import io.iridium4j.validation.annotation.NotBlank;
import io.iridium4j.validation.annotation.NotEmpty;
import io.iridium4j.validation.annotation.NotNull;
import io.iridium4j.validation.annotation.Size;

import javax.lang.model.element.Element;
import javax.lang.model.type.TypeKind;
import javax.lang.model.util.Elements;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Emits checks for presence constraints such as {@link NotNull}, {@link
 * NotBlank}, {@link NotEmpty}, and {@link Size} (direct or composed).
 */
@Internal
public final class PresenceChecks implements ConstraintCheck {

  private final javax.lang.model.util.Types types;
  private final Elements elements;

  /**
   * Creates the check using the given type utilities.
   *
   * @param types    the type utilities
   * @param elements the element utilities
   */
  public PresenceChecks(final javax.lang.model.util.Types types, final Elements elements) {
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

    if (!field.type().getKind().isPrimitive()
      && (merged.isPresent(NotNull.class) || element.getAnnotation(NotNull.class) != null)) {
      statements.add(Violations.when(acc.eq(Expr.nil()), field, "must not be null", Expr.nil()));
    }

    if (merged.isPresent(NotBlank.class) || element.getAnnotation(NotBlank.class) != null) {
      statements.add(Violations.when(acc.eq(Expr.nil()).or(acc.invoke("isBlank")), field, "must not be blank", acc));
    }

    if (merged.isPresent(NotEmpty.class) || element.getAnnotation(NotEmpty.class) != null) {
      statements.add(Violations.when(acc.eq(Expr.nil()).or(this.empty(field, acc)), field, "must not be empty", acc));
    }

    final Optional<MergedAnnotation> mergedSize = merged.get(Size.class);
    if (mergedSize.isPresent()) {
      final int min = mergedSize.get().integer("min", 0);
      final int max = mergedSize.get().integer("max", Integer.MAX_VALUE);
      statements.add(this.sizeCheck(field, acc, min, max));
    } else {
      final Size size = element.getAnnotation(Size.class);
      if (size != null) {
        statements.add(this.sizeCheck(field, acc, size.min(), size.max()));
      }
    }

    return statements;
  }

  private Stmt sizeCheck(final ValidatedField field, final Expr acc, final int min, final int max) {
    return Blocks.ifThen(
      acc.ne(Expr.nil()),
      Blocks.declare(int.class, "size", this.sizeOf(field, acc)),
      Violations.when(
        Exprs.name("size").lt(Expr.lit(min)).or(Exprs.name("size").gt(Expr.lit(max))),
        field,
        "size must be between " + min + " and " + max,
        acc
      )
    );
  }

  private Expr sizeOf(final ValidatedField field, final Expr acc) {
    if (field.type().getKind() == TypeKind.ARRAY) {
      return acc.field("length");
    }

    if (TypeMirrors.isAssignable(this.types, this.elements, field.type(), CharSequence.class)) {
      return acc.invoke("length");
    }

    return acc.invoke("size");
  }

  private Expr empty(final ValidatedField field, final Expr acc) {
    if (field.type().getKind() == TypeKind.ARRAY) {
      return acc.field("length").eq(Expr.lit(0));
    }

    return acc.invoke("isEmpty");
  }
}
