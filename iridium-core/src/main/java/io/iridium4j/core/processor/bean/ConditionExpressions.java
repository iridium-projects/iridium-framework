package io.iridium4j.core.processor.bean;

import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.codegen.code.Types;
import io.iridium4j.codegen.model.Diagnostics;
import io.iridium4j.codegen.model.MergedAnnotation;
import io.iridium4j.codegen.model.MergedAnnotations;
import io.iridium4j.core.component.DefaultBean;
import io.iridium4j.core.condition.BeanConditions;
import io.iridium4j.core.condition.RequiresBean;
import io.iridium4j.core.condition.RequiresMissingBean;
import io.iridium4j.core.condition.RequiresProperty;
import io.iridium4j.forgery.expr.Expr;

import javax.lang.model.element.Element;
import javax.lang.model.type.TypeMirror;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Compile-time helper that translates {@link RequiresProperty},
 * {@link RequiresBean}, {@link RequiresMissingBean}, and {@link DefaultBean}
 * annotations on a bean element into generated {@link BeanConditions}
 * predicate expressions.
 */
final class ConditionExpressions {

  private ConditionExpressions() {
  }

  static boolean isDefaultBean(final Processing processing, final Element element) {
    return MergedAnnotations.from(processing, element).isPresent(DefaultBean.class);
  }

  static Optional<Expr> buildConditionPredicate(final Processing processing, final Element element) {
    final MergedAnnotations merged = MergedAnnotations.from(processing, element);
    final Expr poolParam = Exprs.param("p");
    final List<Expr> checks = new ArrayList<>();

    for (final MergedAnnotation prop : merged.all(RequiresProperty.class)) {
      final String name = resolvePropertyName(prop);
      if (name.isBlank()) {
        Diagnostics.error(processing.messager(), element, "@RequiresProperty must specify a non-blank property name");
        continue;
      }
      final String havingValue = prop.string("havingValue", "");
      final boolean matchIfMissing = prop.bool("matchIfMissing", false);
      checks.add(Exprs.invokeStatic(
        BeanConditions.class,
        "matchesProperty",
        poolParam,
        Expr.lit(name),
        Expr.lit(havingValue),
        Expr.lit(matchIfMissing)
      ));
    }

    for (final MergedAnnotation reqBean : merged.all(RequiresBean.class)) {
      final List<TypeMirror> required = reqBean.typeMirrors("value");
      if (!required.isEmpty()) {
        checks.add(buildBeanCheck("hasBeans", poolParam, required));
      }
    }

    for (final MergedAnnotation missingBean : merged.all(RequiresMissingBean.class)) {
      final List<TypeMirror> missing = missingBean.typeMirrors("value");
      if (!missing.isEmpty()) {
        checks.add(buildBeanCheck("missingBeans", poolParam, missing));
      }
    }

    if (checks.isEmpty()) {
      return Optional.empty();
    }

    Expr combined = checks.getFirst();
    for (int i = 1; i < checks.size(); i++) {
      combined = combined.and(checks.get(i));
    }

    return Optional.of(Expr.lambda(List.of("p"), combined));
  }

  private static String resolvePropertyName(final MergedAnnotation annotation) {
    final String name = annotation.string("name", "");
    if (!name.isBlank()) {
      return name.trim();
    }
    return annotation.string("value", "").trim();
  }

  private static Expr buildBeanCheck(final String methodName, final Expr poolParam, final List<TypeMirror> types) {
    final List<Expr> args = new ArrayList<>(types.size() + 1);
    args.add(poolParam);
    for (final TypeMirror type : types) {
      args.add(Exprs.classLit(Types.raw(type)));
    }
    return Exprs.invokeStatic(BeanConditions.class, methodName, args);
  }
}
