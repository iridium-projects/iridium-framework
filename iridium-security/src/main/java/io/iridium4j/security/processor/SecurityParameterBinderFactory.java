package io.iridium4j.security.processor;

import io.iridium4j.codegen.ServiceProvider;
import io.iridium4j.codegen.code.Blocks;
import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.codegen.model.TypeMirrors;
import io.iridium4j.codegen.write.Body;
import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.security.model.SecurityContext;
import io.iridium4j.security.model.SecurityPrincipal;
import io.iridium4j.web.processor.binding.ParameterBinder;
import io.iridium4j.web.processor.binding.ParameterBinderFactory;
import io.iridium4j.web.processor.binding.convert.RequestValues;

import javax.annotation.processing.Messager;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import java.util.Optional;

/**
 * Registers a {@link ParameterBinder} allowing controller handler methods to
 * accept {@link SecurityContext}, {@link SecurityPrincipal}, or
 * {@code Optional<SecurityPrincipal>} parameters bound from the request's
 * security enforcement outcome.
 */
@ServiceProvider
public final class SecurityParameterBinderFactory implements ParameterBinderFactory {

  @Override
  public ParameterBinder create(
    final Types types,
    final Elements elements,
    final Messager messager,
    final RequestValues values
  ) {
    return new SecurityParameterBinder(types, elements);
  }

  private static final class SecurityParameterBinder implements ParameterBinder {

    private final Types types;
    private final Elements elements;

    private SecurityParameterBinder(final Types types, final Elements elements) {
      this.types = types;
      this.elements = elements;
    }

    @Override
    public boolean matches(final VariableElement parameter) {
      final TypeMirror type = parameter.asType();
      if (TypeMirrors.isSame(this.types, this.elements, type, SecurityContext.class)
        || TypeMirrors.isSame(this.types, this.elements, type, SecurityPrincipal.class)) {
        return true;
      }

      final Optional<TypeMirror> optionalInner = TypeMirrors.optionalValue(this.types, type);
      return optionalInner.isPresent()
        && TypeMirrors.isSame(this.types, this.elements, optionalInner.get(), SecurityPrincipal.class);
    }

    @Override
    public Optional<Expr> emit(final Body body, final VariableElement parameter) {
      final TypeMirror type = parameter.asType();
      final Expr contextExpr = Exprs.name(SecurityRouteContributor.CONTEXT_LOCAL);

      if (TypeMirrors.isSame(this.types, this.elements, type, SecurityContext.class)) {
        return Optional.of(contextExpr);
      }

      final Optional<TypeMirror> optionalInner = TypeMirrors.optionalValue(this.types, type);
      if (optionalInner.isPresent()
        && TypeMirrors.isSame(this.types, this.elements, optionalInner.get(), SecurityPrincipal.class)) {
        return Optional.of(contextExpr.invoke("principal"));
      }

      final String localName = parameter.getSimpleName().toString();
      body.add(Blocks.ifThen(
        contextExpr.invoke("authenticated").not(),
        Blocks.ret(Expr.this_().field(SecurityRouteContributor.ENFORCER_FIELD).invoke(
          "unauthorized",
          Exprs.name(SecurityRouteContributor.REQUEST_PARAM),
          Expr.lit("Authentication required")
        ))
      ));
      body.add(Blocks.declare(
        SecurityPrincipal.class,
        localName,
        contextExpr.invoke("requirePrincipal")
      ));
      return Optional.of(Exprs.name(localName));
    }
  }
}
