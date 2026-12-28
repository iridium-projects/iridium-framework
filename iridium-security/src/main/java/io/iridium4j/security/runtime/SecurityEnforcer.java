package io.iridium4j.security.runtime;

import io.iridium4j.core.component.Component;
import io.iridium4j.core.result.Result;
import io.iridium4j.security.config.SecurityConfig;
import io.iridium4j.security.model.RoleRequirement;
import io.iridium4j.security.model.SecurityContext;
import io.iridium4j.security.model.SecurityDecision;
import io.iridium4j.security.model.SecurityError;
import io.iridium4j.security.model.SecurityOutcome;
import io.iridium4j.security.model.SecurityPrincipal;
import io.iridium4j.security.spi.AccessPolicy;
import io.iridium4j.security.spi.Authenticator;
import io.iridium4j.security.spi.SecurityFailureHandler;
import io.iridium4j.web.response.Response;
import io.iridium4j.web.router.Request;
import lombok.NonNull;

import java.util.List;
import java.util.Optional;

/**
 * Runtime security enforcement engine invoked by generated route handlers.
 *
 * <p>Resolves the request's {@link SecurityContext} across registered
 * {@link Authenticator} beans, evaluates compiled {@link RoleRequirement}s and
 * {@link AccessPolicy} beans, and delegates denials to a custom
 * {@link SecurityFailureHandler} (or {@link DefaultFailureHandler}).
 */
@Component
public final class SecurityEnforcer {

  private final SecurityConfig config;
  private final List<Authenticator> authenticators;
  private final SecurityFailureHandler failureHandler;

  /**
   * Creates the enforcer with its injected configuration and security SPIs.
   *
   * <p>When a single custom {@link SecurityFailureHandler} bean is registered
   * alongside {@link DefaultFailureHandler}, the custom implementation takes
   * precedence.
   *
   * @param config          the security configuration
   * @param authenticators  registered authenticators evaluated in order
   * @param failureHandlers registered failure response handlers
   */
  public SecurityEnforcer(
    final @NonNull SecurityConfig config,
    final @NonNull List<Authenticator> authenticators,
    final @NonNull List<SecurityFailureHandler> failureHandlers
  ) {
    this.config = config;
    this.authenticators = List.copyOf(authenticators);
    this.failureHandler = this.selectFailureHandler(failureHandlers);
  }

  /**
   * Resolves a {@link SecurityContext} for a {@code @Public} route without
   * failing on absent or invalid credentials.
   *
   * @param request the incoming HTTP request
   * @return an allowed outcome with the resolved (possibly anonymous) context
   */
  public SecurityOutcome resolvePublicContext(final Request request) {
    final Result<SecurityContext, SecurityError> resolved = this.authenticate(request);
    if (resolved.isErr()) {
      return SecurityOutcome.allowed(SecurityContext.anonymous());
    }

    return SecurityOutcome.allowed(resolved.unwrap());
  }

  /**
   * Enforces the default policy for routes with no explicit security
   * annotations.
   *
   * @param request        the incoming HTTP request
   * @param resolveContext whether to resolve an optional context even when
   *                       {@code defaultDeny} is {@code false}
   * @return the enforcement outcome
   */
  public SecurityOutcome enforceDefault(final Request request, final boolean resolveContext) {
    if (!this.config.defaultDeny()) {
      return resolveContext
        ? this.resolvePublicContext(request)
        : SecurityOutcome.allowed(SecurityContext.anonymous());
    }

    return this.enforce(request, true, List.of(), List.of());
  }

  /**
   * Enforces authentication, typed role requirements, and custom access
   * policies for a protected route.
   *
   * @param request              the incoming HTTP request
   * @param requireAuthenticated whether an authenticated principal is required
   * @param roleRequirements     compiled role requirements (all must pass)
   * @param policies             access policy beans to evaluate in order
   * @return the enforcement outcome
   */
  public SecurityOutcome enforce(
    final Request request,
    final boolean requireAuthenticated,
    final List<RoleRequirement> roleRequirements,
    final List<? extends AccessPolicy> policies
  ) {
    final Result<SecurityContext, SecurityError> authResult = this.authenticate(request);
    if (authResult.isErr()) {
      final SecurityError error = authResult.unwrapErr();
      return SecurityOutcome.denied(
        SecurityContext.anonymous(),
        this.unauthorized(request, error.message())
      );
    }

    final SecurityContext context = authResult.unwrap();
    final boolean needsAuth = requireAuthenticated || (roleRequirements != null && !roleRequirements.isEmpty());
    if (needsAuth && !context.authenticated()) {
      return SecurityOutcome.denied(context, this.unauthorized(request, "Authentication required"));
    }

    if (roleRequirements != null && !roleRequirements.isEmpty()) {
      final SecurityPrincipal principal = context.requirePrincipal();
      for (final RoleRequirement requirement : roleRequirements) {
        if (!requirement.satisfiedBy(principal)) {
          return SecurityOutcome.denied(context, this.forbidden(request, "Insufficient role permissions"));
        }
      }
    }

    if (policies != null) {
      for (final AccessPolicy policy : policies) {
        final SecurityDecision decision = policy.evaluate(request, context);
        if (decision instanceof final SecurityDecision.Deny deny) {
          return SecurityOutcome.denied(context, this.toDenialResponse(request, deny));
        }
      }
    }

    return SecurityOutcome.allowed(context);
  }

  /**
   * Builds a {@code 401 Unauthorized} response via the active failure handler.
   *
   * @param request the incoming HTTP request
   * @param reason  the denial reason
   * @return the denial response
   */
  public Response<?> unauthorized(final Request request, final String reason) {
    return this.failureHandler.onUnauthorized(request, reason);
  }

  /**
   * Builds a {@code 403 Forbidden} response via the active failure handler.
   *
   * @param request the incoming HTTP request
   * @param reason  the denial reason
   * @return the denial response
   */
  public Response<?> forbidden(final Request request, final String reason) {
    return this.failureHandler.onForbidden(request, reason);
  }

  private SecurityFailureHandler selectFailureHandler(final List<SecurityFailureHandler> handlers) {
    final List<SecurityFailureHandler> custom = handlers.stream()
      .filter(handler -> !(handler instanceof DefaultFailureHandler))
      .toList();
    if (custom.size() > 1) {
      throw new IllegalStateException(
        "Expected at most one custom SecurityFailureHandler bean, but found " + custom.size()
      );
    }
    if (custom.size() == 1) {
      return custom.getFirst();
    }

    return handlers.stream()
      .filter(DefaultFailureHandler.class::isInstance)
      .findFirst()
      .orElseGet(DefaultFailureHandler::new);
  }

  private Result<SecurityContext, SecurityError> authenticate(final Request request) {
    for (final Authenticator authenticator : this.authenticators) {
      final Result<Optional<SecurityPrincipal>, SecurityError> attempt = authenticator.authenticate(request);
      if (attempt.isErr()) {
        return Result.err(attempt.unwrapErr());
      }

      final Optional<SecurityPrincipal> principal = attempt.unwrap();
      if (principal.isPresent()) {
        return Result.ok(SecurityContext.of(principal.get()));
      }
    }

    return Result.ok(SecurityContext.anonymous());
  }

  private Response<?> toDenialResponse(final Request request, final SecurityDecision.Deny deny) {
    if (deny.status() == 401) {
      return this.unauthorized(request, deny.reason());
    }
    if (deny.status() == 403) {
      return this.forbidden(request, deny.reason());
    }

    return Response.status(deny.status()).body(deny.reason());
  }
}
