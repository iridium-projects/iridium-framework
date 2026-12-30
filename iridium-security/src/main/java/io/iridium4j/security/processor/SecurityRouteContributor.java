package io.iridium4j.security.processor;

import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.ServiceProvider;
import io.iridium4j.codegen.code.Blocks;
import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.codegen.code.Literals;
import io.iridium4j.codegen.code.Reifiable;
import io.iridium4j.codegen.code.Types;
import io.iridium4j.codegen.model.Diagnostics;
import io.iridium4j.codegen.model.TypeMirrors;
import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.security.model.RoleMatch;
import io.iridium4j.security.model.RoleRequirement;
import io.iridium4j.security.model.SecurityContext;
import io.iridium4j.security.model.SecurityHeaderSpec;
import io.iridium4j.security.model.SecurityOutcome;
import io.iridium4j.security.model.SecurityPrincipal;
import io.iridium4j.security.runtime.SecurityEnforcer;
import io.iridium4j.security.runtime.SecurityHeaderApplier;
import io.iridium4j.web.processor.route.RouteHandlerContext;
import io.iridium4j.web.processor.route.RouteHandlerContributor;

import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.TypeMirror;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Compiles controller and method security annotations directly into
 * {@code iridium-web} generated route handlers via
 * {@link RouteHandlerContributor}.
 */
@ServiceProvider
public final class SecurityRouteContributor implements RouteHandlerContributor {

  static final String ENFORCER_FIELD = "_securityEnforcer";
  static final String HEADERS_FIELD = "_securityHeaders";
  static final String CONTEXT_LOCAL = "_securityContext";
  static final String REQUEST_PARAM = "_request";

  @Override
  public boolean contribute(final RouteHandlerContext context) {
    final Processing processing = context.processing();
    final SecurityRuleCollector collector = new SecurityRuleCollector(processing);

    final SecurityRuleSpec.Collected controllerRules = collector.collect(context.controller());
    final SecurityRuleSpec.Collected methodRules = collector.collect(context.method());
    final SecurityRuleSpec.Collected effective = collector.merge(controllerRules, methodRules);
    if (effective.hasError()) {
      return false;
    }

    final ParameterInspection params = this.inspectParameters(processing, context.method());
    if (effective.publicEndpoint() && params.requiresPrincipal) {
      Diagnostics.error(
        processing.messager(),
        params.principalParameter,
        "@Public endpoint cannot declare a non-optional SecurityPrincipal parameter; use Optional<SecurityPrincipal> or SecurityContext instead"
      );
      return false;
    }

    this.contributeHeaders(context, effective.headers());

    final boolean needsEnforcer = !effective.publicEndpoint() || params.needsContext;
    if (!needsEnforcer) {
      return true;
    }

    context.addField(
      SecurityEnforcer.class,
      ENFORCER_FIELD,
      context.constructorPool().invoke("get", Exprs.classLit(SecurityEnforcer.class))
    );

    if (effective.hasAuthRules()) {
      this.contributeProtectedGuard(context, effective, params.needsContext);
      return true;
    }

    if (effective.publicEndpoint()) {
      this.contributePublicContext(context);
      return true;
    }

    this.contributeDefaultGuard(context, params.needsContext);
    return true;
  }

  private void contributeProtectedGuard(
    final RouteHandlerContext context,
    final SecurityRuleSpec.Collected effective,
    final boolean needsContext
  ) {
    final List<Expr> roleExprs = new ArrayList<>(effective.roleEntries().size());
    for (final SecurityRuleSpec.RoleEntry roleEntry : effective.roleEntries()) {
      final List<Expr> args = new ArrayList<>(roleEntry.constantNames().size() + 1);
      args.add(Exprs.staticField(RoleMatch.class, roleEntry.match().name()));
      for (final String constantName : roleEntry.constantNames()) {
        args.add(Exprs.staticField(Types.of(roleEntry.enumType()), constantName));
      }
      roleExprs.add(Exprs.invokeStatic(RoleRequirement.class, "of", args));
    }

    final List<Expr> policyExprs = new ArrayList<>(effective.policyEntries().size());
    for (int i = 0; i < effective.policyEntries().size(); i++) {
      final var policyType = Types.of(effective.policyEntries().get(i).policyType());
      final String fieldName = "_securityPolicy" + i;
      context.addField(
        policyType,
        fieldName,
        context.constructorPool().invoke("get", Exprs.classLit(policyType))
      );
      policyExprs.add(Expr.this_().field(fieldName));
    }

    final Expr enforceCall = Expr.this_().field(ENFORCER_FIELD).invoke(
      "enforce",
      Exprs.name(REQUEST_PARAM),
      Expr.lit(effective.authenticated()),
      Exprs.invokeStatic(List.class, "of", roleExprs),
      Exprs.invokeStatic(List.class, "of", policyExprs)
    );
    this.emitOutcomeGuard(context, enforceCall, needsContext);
  }

  private void contributePublicContext(final RouteHandlerContext context) {
    final String outcome = context.nextName("_securityOutcome");
    context.addBefore(Blocks.declare(
      SecurityOutcome.class,
      outcome,
      Expr.this_().field(ENFORCER_FIELD).invoke("resolvePublicContext", Exprs.name(REQUEST_PARAM))
    ));
    context.addBefore(Blocks.declare(
      SecurityContext.class,
      CONTEXT_LOCAL,
      Exprs.name(outcome).invoke("context")
    ));
  }

  private void contributeDefaultGuard(final RouteHandlerContext context, final boolean needsContext) {
    final Expr enforceCall = Expr.this_().field(ENFORCER_FIELD).invoke(
      "enforceDefault",
      Exprs.name(REQUEST_PARAM),
      Expr.lit(needsContext)
    );
    this.emitOutcomeGuard(context, enforceCall, needsContext);
  }

  private void emitOutcomeGuard(
    final RouteHandlerContext context,
    final Expr outcomeExpr,
    final boolean needsContext
  ) {
    final String outcome = context.nextName("_securityOutcome");
    context.addBefore(Blocks.declare(SecurityOutcome.class, outcome, outcomeExpr));
    context.addBefore(Blocks.ifThen(
      Exprs.name(outcome).invoke("isDenied"),
      Blocks.ret(Exprs.name(outcome).invoke("deniedResponse"))
    ));
    if (needsContext) {
      context.addBefore(Blocks.declare(
        SecurityContext.class,
        CONTEXT_LOCAL,
        Exprs.name(outcome).invoke("context")
      ));
    }
  }

  private void contributeHeaders(final RouteHandlerContext context, final SecurityHeaderSpec spec) {
    context.addField(
      SecurityHeaderApplier.class,
      HEADERS_FIELD,
      context.constructorPool().invoke("get", Exprs.classLit(SecurityHeaderApplier.class))
    );

    final Expr specExpr = Literals.reify(new ReifiableHeaderSpec(spec));

    context.addResponseTransform(response ->
      Expr.this_().field(HEADERS_FIELD).invoke("apply", response, specExpr)
    );
  }

  private record ReifiableHeaderSpec(SecurityHeaderSpec spec) implements Reifiable {

    @Override
    public Expr toExpr() {
      if (this.spec.isEmpty()) {
        return Exprs.staticField(SecurityHeaderSpec.class, "EMPTY");
      }
      return Exprs.new_(
        SecurityHeaderSpec.class,
        Literals.reify(this.spec.contentSecurityPolicy()),
        Literals.reify(this.spec.frameOptions()),
        Literals.reify(this.spec.contentTypeOptions()),
        Literals.reify(this.spec.referrerPolicy()),
        Literals.reify(this.spec.strictTransportSecurity()),
        Literals.reify(this.spec.permissionsPolicy())
      );
    }
  }

  private ParameterInspection inspectParameters(final Processing processing, final ExecutableElement method) {
    boolean needsContext = false;
    boolean requiresPrincipal = false;
    VariableElement principalParam = null;

    for (final VariableElement parameter : method.getParameters()) {
      final TypeMirror type = parameter.asType();
      if (TypeMirrors.isSame(processing.types(), processing.elements(), type, SecurityContext.class)) {
        needsContext = true;
        continue;
      }

      if (TypeMirrors.isSame(processing.types(), processing.elements(), type, SecurityPrincipal.class)) {
        needsContext = true;
        requiresPrincipal = true;
        principalParam = parameter;
        continue;
      }

      final Optional<TypeMirror> optionalInner = TypeMirrors.optionalValue(processing.types(), type);
      if (optionalInner.isPresent()
        && TypeMirrors.isSame(processing.types(), processing.elements(), optionalInner.get(), SecurityPrincipal.class)) {
        needsContext = true;
      }
    }

    return new ParameterInspection(needsContext, requiresPrincipal, principalParam);
  }

  private record ParameterInspection(
    boolean needsContext,
    boolean requiresPrincipal,
    VariableElement principalParameter
  ) {
  }
}
