package io.iridium4j.security.runtime;

import io.iridium4j.core.result.Result;
import io.iridium4j.security.config.SecurityConfig;
import io.iridium4j.security.model.RoleMatch;
import io.iridium4j.security.model.RoleRequirement;
import io.iridium4j.security.model.SecurityDecision;
import io.iridium4j.security.model.SecurityError;
import io.iridium4j.security.model.SecurityHeaderSpec;
import io.iridium4j.security.model.SecurityOutcome;
import io.iridium4j.security.model.SecurityPrincipal;
import io.iridium4j.security.spi.AccessPolicy;
import io.iridium4j.security.spi.Authenticator;
import io.iridium4j.security.spi.Role;
import io.iridium4j.security.spi.SecurityFailureHandler;
import io.iridium4j.web.response.Response;
import io.iridium4j.web.router.Request;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class SecurityEnforcerTest {

  enum TestRole implements Role {
    USER,
    ADMIN,
    AUDITOR
  }

  @Test
  void enforcesAuthenticationRolesAndPoliciesInOrder() {
    final Authenticator headerAuth = request -> {
      final String token = request.header("Authorization");
      if (token == null) {
        return Result.ok(Optional.empty());
      }
      if ("Bearer expired".equals(token)) {
        return Result.err(SecurityError.expiredToken("Token expired"));
      }
      if ("Bearer user".equals(token)) {
        return Result.ok(Optional.of(SecurityPrincipal.of("u1", Set.of(TestRole.USER))));
      }
      if ("Bearer admin".equals(token)) {
        return Result.ok(Optional.of(SecurityPrincipal.of("a1", Set.of(TestRole.ADMIN))));
      }
      if ("Bearer super".equals(token)) {
        return Result.ok(Optional.of(SecurityPrincipal.of("s1", Set.of(TestRole.ADMIN, TestRole.AUDITOR))));
      }
      return Result.err(SecurityError.invalidCredentials("Unknown token"));
    };

    final SecurityEnforcer enforcer = new SecurityEnforcer(
      SecurityConfig.defaults(),
      List.of(headerAuth),
      List.of(new DefaultFailureHandler())
    );

    final RoleRequirement requireAll = RoleRequirement.of(RoleMatch.ALL, TestRole.ADMIN, TestRole.AUDITOR);
    final AccessPolicy tenantPolicy = (req, ctx) -> "acme".equals(req.header("X-Tenant"))
      ? SecurityDecision.allow()
      : SecurityDecision.forbidden("Wrong tenant");

    final SecurityOutcome anon = enforcer.enforce(this.request(Map.of()), true, List.of(requireAll), List.of(tenantPolicy));
    assertTrue(anon.isDenied());
    assertEquals(401, anon.deniedResponse().status());

    final SecurityOutcome expired = enforcer.enforce(
      this.request(Map.of("Authorization", List.of("Bearer expired"))),
      true,
      List.of(),
      List.of()
    );
    assertTrue(expired.isDenied());
    assertEquals(401, expired.deniedResponse().status());
    assertEquals("Token expired", expired.deniedResponse().body());

    final SecurityOutcome missingSecondRole = enforcer.enforce(
      this.request(Map.of("Authorization", List.of("Bearer admin"), "X-Tenant", List.of("acme"))),
      false,
      List.of(requireAll),
      List.of(tenantPolicy)
    );
    assertTrue(missingSecondRole.isDenied());
    assertEquals(403, missingSecondRole.deniedResponse().status());

    final SecurityOutcome deniedPolicy = enforcer.enforce(
      this.request(Map.of("Authorization", List.of("Bearer super"), "X-Tenant", List.of("other"))),
      false,
      List.of(requireAll),
      List.of(tenantPolicy)
    );
    assertTrue(deniedPolicy.isDenied());
    assertEquals(403, deniedPolicy.deniedResponse().status());
    assertEquals("Wrong tenant", deniedPolicy.deniedResponse().body());

    final SecurityOutcome allowed = enforcer.enforce(
      this.request(Map.of("Authorization", List.of("Bearer super"), "X-Tenant", List.of("acme"))),
      false,
      List.of(requireAll),
      List.of(tenantPolicy)
    );
    assertTrue(allowed.isAllowed());
    assertEquals("s1", allowed.context().requirePrincipal().subject());
  }

  @Test
  void honoursDefaultDenyAndCustomFailureHandler() {
    final SecurityFailureHandler custom = new SecurityFailureHandler() {
      @Override
      public Response<?> onUnauthorized(final Request request, final String reason) {
        return Response.status(401).header("WWW-Authenticate", "Bearer").body("custom-401:" + reason);
      }

      @Override
      public Response<?> onForbidden(final Request request, final String reason) {
        return Response.status(403).body("custom-403:" + reason);
      }
    };

    final SecurityConfig defaultDenyConfig = new SecurityConfig(
      true, true, "nosniff", "DENY", "no-referrer", null, null, null
    );
    final SecurityEnforcer enforcer = new SecurityEnforcer(
      defaultDenyConfig,
      List.of(),
      List.of(new DefaultFailureHandler(), custom)
    );

    final SecurityOutcome denied = enforcer.enforceDefault(this.request(Map.of()), false);
    assertTrue(denied.isDenied());
    assertEquals(401, denied.deniedResponse().status());
    assertEquals("Bearer", denied.deniedResponse().header("WWW-Authenticate"));
    assertEquals("custom-401:Authentication required", denied.deniedResponse().body());
  }

  @Test
  void appliesDefaultHeadersAndRespectsRouteOverrides() {
    final SecurityConfig config = new SecurityConfig(
      false,
      true,
      "nosniff",
      "DENY",
      "no-referrer",
      "default-src 'none'",
      null,
      null
    );
    final SecurityHeaderApplier applier = new SecurityHeaderApplier(config);

    final Response<?> baseline = applier.apply(
      Response.ok("ok").withHeader("Referrer-Policy", "strict-origin"),
      SecurityHeaderSpec.EMPTY
    );
    assertEquals("nosniff", baseline.header("X-Content-Type-Options"));
    assertEquals("DENY", baseline.header("X-Frame-Options"));
    assertEquals("strict-origin", baseline.header("Referrer-Policy"));
    assertEquals("default-src 'none'", baseline.header("Content-Security-Policy"));
    assertNull(baseline.header("Strict-Transport-Security"));

    final SecurityHeaderSpec override = new SecurityHeaderSpec(
      "default-src 'self'",
      "SAMEORIGIN",
      null,
      null,
      "max-age=31536000",
      null
    );
    final Response<?> overridden = applier.apply(Response.ok("ok"), override);
    assertEquals("default-src 'self'", overridden.header("Content-Security-Policy"));
    assertEquals("SAMEORIGIN", overridden.header("X-Frame-Options"));
    assertEquals("max-age=31536000", overridden.header("Strict-Transport-Security"));
    assertEquals("nosniff", overridden.header("X-Content-Type-Options"));
  }

  private Request request(final Map<String, List<String>> headers) {
    return new Request("GET", "/test", headers, Map.of(), Map.of(), null);
  }
}
