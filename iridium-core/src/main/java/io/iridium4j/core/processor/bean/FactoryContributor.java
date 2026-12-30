package io.iridium4j.core.processor.bean;

import io.iridium4j.codegen.ServiceProvider;
import io.iridium4j.codegen.bean.BeanContributor;
import io.iridium4j.codegen.bean.BeanRegistration;
import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.codegen.code.Types;
import io.iridium4j.codegen.model.Elements;
import io.iridium4j.codegen.model.MergedAnnotations;
import io.iridium4j.core.bean.Bean;
import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.forgery.model.TypeRef;

import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Registers beans produced by {@link Bean} factory methods (directly or via
 * composed meta-annotations), honoring {@link io.iridium4j.core.component.DefaultBean}
 * and declarative {@code @Requires*} conditions.
 */
@ServiceProvider
public final class FactoryContributor implements BeanContributor {

  /**
   * Contributes registrations for every {@link Bean} method in the round.
   *
   * @param registration the registration being built
   */
  @Override
  public void contribute(final BeanRegistration registration) {
    final Set<ExecutableElement> methods = new LinkedHashSet<>(registration.methods(Bean.class));
    for (final TypeElement type : Elements.allTypes(registration.processing.round(), ElementKind.CLASS, ElementKind.RECORD)) {
      final List<? extends Element> enclosed = type.getEnclosedElements();
      if (enclosed == null) {
        continue;
      }
      for (final Element member : enclosed) {
        if (member.getKind() == ElementKind.METHOD
          && member instanceof final ExecutableElement method
          && MergedAnnotations.from(registration.processing, method).isPresent(Bean.class)) {
          methods.add(method);
        }
      }
    }

    for (final ExecutableElement method : methods) {
      if (!(method.getEnclosingElement() instanceof final TypeElement enclosing)
        || !registration.isRegistered(enclosing)) {
        registration.error(method, "@Bean methods must be declared on a @Register type");
        continue;
      }

      final String name = method.getSimpleName().toString();
      final TypeRef returnType = Types.raw(method.getReturnType());
      final Expr factory = Exprs.invoke(registration.get(enclosing), name, registration.args(method));
      final boolean defaultBean = ConditionExpressions.isDefaultBean(registration.processing, method);
      final Optional<Expr> condition = ConditionExpressions.buildConditionPredicate(registration.processing, method);

      if (condition.isPresent()) {
        registration.registerConditional(method, name, returnType, defaultBean, condition.get(), factory);
      } else if (defaultBean) {
        registration.registerDefault(method, name, returnType, factory);
      } else {
        registration.register(method, name, returnType, factory);
      }
    }
  }
}
