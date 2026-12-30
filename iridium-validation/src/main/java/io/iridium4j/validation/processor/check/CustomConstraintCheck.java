package io.iridium4j.validation.processor.check;

import io.iridium4j.codegen.code.Types;
import io.iridium4j.codegen.model.MergedAnnotation;
import io.iridium4j.codegen.model.MergedAnnotations;
import io.iridium4j.core.annotation.Internal;
import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.forgery.model.TypeRef;
import io.iridium4j.forgery.stmt.Stmt;
import io.iridium4j.validation.Validation;
import io.iridium4j.validation.annotation.Constraint;

import javax.lang.model.element.Element;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.Elements;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Emits checks for custom constraint annotations declaring
 * {@link Constraint#validatedBy()}.
 */
@Internal
public final class CustomConstraintCheck implements ConstraintCheck {

  private final Elements elements;

  /**
   * Creates a custom constraint check using the given element utilities.
   *
   * @param elements element utilities
   */
  public CustomConstraintCheck(final Elements elements) {
    this.elements = elements;
  }

  @Override
  public List<Stmt> emit(final ValidatedField field, final Map<String, String> patterns) {
    final Element element = field.element();
    if (element == null || !(element.getEnclosingElement() instanceof final TypeElement owner)) {
      return List.of();
    }

    final MergedAnnotations merged = MergedAnnotations.from(this.elements, element);
    final List<Stmt> statements = new ArrayList<>();
    final Set<String> emitted = new LinkedHashSet<>();

    for (final MergedAnnotation constraintMeta : merged.all(Constraint.class)) {
      final List<TypeMirror> validators = constraintMeta.typeMirrors("validatedBy");
      if (validators.isEmpty() || constraintMeta.metaSource() == null) {
        continue;
      }

      final MergedAnnotation customAnnotation = constraintMeta.metaSource();
      if (customAnnotation.annotationType() == null) {
        continue;
      }

      final String rawMessage = customAnnotation.string("message", "is invalid");
      final String message = rawMessage.isBlank() ? "is invalid" : rawMessage;
      final TypeRef annotationRef = Types.of(customAnnotation.annotationType());
      final TypeRef ownerRef = Types.raw(owner.asType());

      for (final TypeMirror validatorMirror : validators) {
        final TypeRef validatorRef = Types.raw(validatorMirror);
        final String key = validatorRef + "#" + customAnnotation.qualifiedName();
        if (!emitted.add(key)) {
          continue;
        }

        final Expr invalid = Expr.template(
          "!$T.validateCustom($T.class, $T.class, $T.class, $S, $L)",
          Validation.class,
          validatorRef,
          annotationRef,
          ownerRef,
          field.name(),
          field.accessor()
        );
        statements.add(Violations.when(invalid, field, message, field.accessor()));
      }
    }

    return statements;
  }
}
