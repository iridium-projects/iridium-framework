package io.iridium4j.security.processor;

import io.iridium4j.codegen.test.CompilationResult;
import io.iridium4j.codegen.test.CompilationTester;
import io.iridium4j.codegen.test.SourceFile;
import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.result.Result;
import io.iridium4j.security.config.SecurityConfig;
import io.iridium4j.security.model.SecurityClaims;
import io.iridium4j.security.model.SecurityError;
import io.iridium4j.security.model.SecurityPrincipal;
import io.iridium4j.security.runtime.DefaultFailureHandler;
import io.iridium4j.security.runtime.EnumRoleIndex;
import io.iridium4j.security.runtime.SecurityEnforcer;
import io.iridium4j.security.runtime.SecurityHeaderApplier;
import io.iridium4j.security.spi.AccessPolicy;
import io.iridium4j.security.spi.Authenticator;
import io.iridium4j.security.spi.Role;
import io.iridium4j.web.processor.WebProcessor;
import io.iridium4j.web.router.Router;
import io.iridium4j.web.test.HttpTestClient;
import io.iridium4j.web.webserver.WebRegistrar;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

final class SecurityProcessorIntegrationTest {

  @Test
  void compilesAndEnforcesComposedEnumRolesPoliciesHeadersAndPrincipalBinding() throws Exception {
    try (CompilationResult result = CompilationTester.compile(
      List.of(new SecurityAnnotationProcessor(), new WebProcessor()),
      SourceFile.of("app.AppRole", """
        package app;

        import io.iridium4j.security.spi.Role;

        public enum AppRole implements Role {
          USER("app_user"),
          ADMIN("realm-admin"),
          AUDITOR("realm-auditor");

          private final String external;

          AppRole(final String external) {
            this.external = external;
          }

          @Override
          public String externalName() {
            return this.external;
          }
        }
        """),
      SourceFile.of("app.AllowedRoles", """
        package app;

        import io.iridium4j.security.annotation.RoleRule;
        import java.lang.annotation.ElementType;
        import java.lang.annotation.Retention;
        import java.lang.annotation.RetentionPolicy;
        import java.lang.annotation.Target;

        @RoleRule
        @Target({ ElementType.TYPE, ElementType.METHOD, ElementType.ANNOTATION_TYPE })
        @Retention(RetentionPolicy.CLASS)
        public @interface AllowedRoles {
          AppRole[] value();
        }
        """),
      SourceFile.of("app.RequireAllRoles", """
        package app;

        import io.iridium4j.security.annotation.RoleRule;
        import io.iridium4j.security.model.RoleMatch;
        import java.lang.annotation.ElementType;
        import java.lang.annotation.Retention;
        import java.lang.annotation.RetentionPolicy;
        import java.lang.annotation.Target;

        @RoleRule(match = RoleMatch.ALL)
        @Target({ ElementType.TYPE, ElementType.METHOD, ElementType.ANNOTATION_TYPE })
        @Retention(RetentionPolicy.CLASS)
        public @interface RequireAllRoles {
          AppRole[] value();
        }
        """),
      SourceFile.of("app.AdminOnly", """
        package app;

        import io.iridium4j.security.annotation.SecurityHeaders;
        import java.lang.annotation.ElementType;
        import java.lang.annotation.Retention;
        import java.lang.annotation.RetentionPolicy;
        import java.lang.annotation.Target;

        @AllowedRoles(AppRole.ADMIN)
        @SecurityHeaders(
          contentSecurityPolicy = "default-src 'self'",
          frameOptions = "SAMEORIGIN"
        )
        @Target({ ElementType.TYPE, ElementType.METHOD })
        @Retention(RetentionPolicy.CLASS)
        public @interface AdminOnly {
        }
        """),
      SourceFile.of("app.TenantPolicy", """
        package app;

        import io.iridium4j.core.component.Component;
        import io.iridium4j.security.model.SecurityContext;
        import io.iridium4j.security.model.SecurityDecision;
        import io.iridium4j.security.spi.AccessPolicy;
        import io.iridium4j.web.router.Request;

        @Component
        public final class TenantPolicy implements AccessPolicy {
          @Override
          public SecurityDecision evaluate(final Request request, final SecurityContext context) {
            return "acme".equals(request.header("X-Tenant"))
              ? SecurityDecision.allow()
              : SecurityDecision.forbidden("Tenant header required");
          }
        }
        """),
      SourceFile.of("app.AdminController", """
        package app;

        import io.iridium4j.security.annotation.Public;
        import io.iridium4j.security.annotation.SecurityPolicy;
        import io.iridium4j.security.model.SecurityContext;
        import io.iridium4j.security.model.SecurityPrincipal;
        import io.iridium4j.web.controller.RestController;
        import io.iridium4j.web.controller.mapping.GET;
        import io.iridium4j.web.response.Response;

        import java.util.Optional;

        @AdminOnly
        @RestController("/admin")
        public final class AdminController {

          @GET("/me")
          public Response<String> me(final SecurityPrincipal principal) {
            return Response.ok("admin:" + principal.subject());
          }

          @RequireAllRoles({ AppRole.ADMIN, AppRole.AUDITOR })
          @SecurityPolicy(TenantPolicy.class)
          @GET("/audit")
          public Response<String> audit(final SecurityContext context) {
            return Response.ok("audit:" + context.requirePrincipal().subject());
          }

          @Public
          @GET("/status")
          public Response<String> status(final Optional<SecurityPrincipal> principal) {
            return Response.ok("status:" + principal.map(SecurityPrincipal::subject).orElse("anon"));
          }
        }
        """),
      SourceFile.of("app.OpenController", """
        package app;

        import io.iridium4j.web.controller.RestController;
        import io.iridium4j.web.controller.mapping.GET;
        import io.iridium4j.web.response.Response;

        @RestController("/open")
        public final class OpenController {
          @GET("/ping")
          public Response<String> ping() {
            return Response.ok("pong");
          }
        }
        """)
    )) {
      result.assertSucceeded();

      final Path serviceFile = result.classesDir()
        .resolve("META-INF/services/io.iridium4j.web.webserver.WebRegistrar");
      assertTrue(Files.exists(serviceFile), "WebRegistrar service file missing");
      final String registrarClass = Files.readString(serviceFile).trim();

      @SuppressWarnings("unchecked")
      final Class<? extends Enum<?>> rawRoleClass = (Class<? extends Enum<?>>) result.loadClass("app.AppRole");
      final EnumRoleIndex<?> roleIndex = this.createIndex(rawRoleClass);

      final Authenticator authenticator = request -> {
        final String header = request.header("X-Roles");
        if (header == null) {
          return Result.ok(Optional.empty());
        }
        if ("INVALID".equals(header)) {
          return Result.err(SecurityError.invalidCredentials("Bad token"));
        }
        final List<String> rawRoles = Arrays.stream(header.split(","))
          .map(String::trim)
          .filter(s -> !s.isEmpty())
          .toList();
        final Set<? extends Role> roles = roleIndex.mapAll(rawRoles);
        final SecurityClaims claims = SecurityClaims.of("alice", rawRoles);
        return Result.ok(Optional.of(SecurityPrincipal.of("alice", roles, claims)));
      };

      final WebRegistrar registrar = (WebRegistrar) result.loadClass(registrarClass).getDeclaredConstructor().newInstance();
      final Object adminController = result.loadClass("app.AdminController").getDeclaredConstructor().newInstance();
      final Object openController = result.loadClass("app.OpenController").getDeclaredConstructor().newInstance();
      final AccessPolicy tenantPolicy = (AccessPolicy) result.loadClass("app.TenantPolicy").getDeclaredConstructor().newInstance();

      final HttpTestClient client = this.buildClient(
        registrar,
        SecurityConfig.defaults(),
        authenticator,
        adminController,
        openController,
        tenantPolicy
      );

      // @AdminOnly route: 401 when anonymous, 403 for USER, 200 for ADMIN with composed headers
      client.get("/admin/me").send().expectStatus(401);
      client.get("/admin/me").header("X-Roles", "INVALID").send().expectStatus(401);
      client.get("/admin/me").header("X-Roles", "app_user").send().expectStatus(403);
      client.get("/admin/me").header("X-Roles", "realm-admin").send()
        .expectOk()
        .expectBodyContains("admin:alice")
        .expectHeader("Content-Security-Policy", "default-src 'self'")
        .expectHeader("X-Frame-Options", "SAMEORIGIN")
        .expectHeader("X-Content-Type-Options", "nosniff");

      // @RequireAllRoles + @SecurityPolicy: requires BOTH roles AND X-Tenant header
      client.get("/admin/audit").header("X-Roles", "realm-admin").header("X-Tenant", "acme").send().expectStatus(403);
      client.get("/admin/audit").header("X-Roles", "realm-admin,realm-auditor").send().expectStatus(403);
      client.get("/admin/audit")
        .header("X-Roles", "realm-admin,realm-auditor")
        .header("X-Tenant", "acme")
        .send()
        .expectOk()
        .expectBodyContains("audit:alice");

      // @Public method overrides class-level @AdminOnly while preserving controller @SecurityHeaders
      client.get("/admin/status").send()
        .expectOk()
        .expectBodyContains("status:anon")
        .expectHeader("X-Frame-Options", "SAMEORIGIN");
      client.get("/admin/status").header("X-Roles", "app_user").send()
        .expectOk()
        .expectBodyContains("status:alice");

      // Unannotated route is open when defaultDeny=false
      client.get("/open/ping").send().expectOk().expectBodyContains("pong");

      // Re-wire with defaultDeny=true: unannotated route now requires auth, @Public still open
      final SecurityConfig strictConfig = new SecurityConfig(
        true, true, "nosniff", "DENY", "no-referrer", null, null, null
      );
      final HttpTestClient strictClient = this.buildClient(
        registrar,
        strictConfig,
        authenticator,
        adminController,
        openController,
        tenantPolicy
      );
      strictClient.get("/open/ping").send().expectStatus(401);
      strictClient.get("/open/ping").header("X-Roles", "app_user").send().expectOk().expectBodyContains("pong");
      strictClient.get("/admin/status").send().expectOk().expectBodyContains("status:anon");
    }
  }

  @Test
  void rejectsInvalidRoleRuleDefinitionsAndConflictingAnnotationsAtCompileTime() {
    // 1. @RoleRule with String[] value()
    try (CompilationResult stringRole = CompilationTester.compile(
      new SecurityAnnotationProcessor(),
      SourceFile.of("bad.BadStringRoles", """
        package bad;

        import io.iridium4j.security.annotation.RoleRule;
        import java.lang.annotation.Retention;
        import java.lang.annotation.RetentionPolicy;

        @RoleRule
        @Retention(RetentionPolicy.CLASS)
        public @interface BadStringRoles {
          String[] value();
        }
        """)
    )) {
      stringRole.assertFailed().assertErrorContaining("must return an enum");
    }

    // 2. @RoleRule with enum NOT implementing Role
    try (CompilationResult nonRoleEnum = CompilationTester.compile(
      new SecurityAnnotationProcessor(),
      SourceFile.of("bad.PlainEnum", """
        package bad;

        public enum PlainEnum { A, B }
        """),
      SourceFile.of("bad.BadEnumRoles", """
        package bad;

        import io.iridium4j.security.annotation.RoleRule;
        import java.lang.annotation.Retention;
        import java.lang.annotation.RetentionPolicy;

        @RoleRule
        @Retention(RetentionPolicy.CLASS)
        public @interface BadEnumRoles {
          PlainEnum[] value();
        }
        """)
    )) {
      nonRoleEnum.assertFailed().assertErrorContaining("must implement io.iridium4j.security.spi.Role");
    }

    // 3. @Public combined with @Authenticated on same method
    try (CompilationResult conflict = CompilationTester.compile(
      List.of(new SecurityAnnotationProcessor(), new WebProcessor()),
      SourceFile.of("bad.ConflictController", """
        package bad;

        import io.iridium4j.security.annotation.Authenticated;
        import io.iridium4j.security.annotation.Public;
        import io.iridium4j.web.controller.RestController;
        import io.iridium4j.web.controller.mapping.GET;
        import io.iridium4j.web.response.Response;

        @RestController("/conflict")
        public final class ConflictController {
          @Public
          @Authenticated
          @GET("/bad")
          public Response<String> bad() {
            return Response.ok("nope");
          }
        }
        """)
    )) {
      conflict.assertFailed().assertErrorContaining("@Public cannot be combined");
    }

    // 4. @Public endpoint requiring non-optional SecurityPrincipal
    try (CompilationResult publicPrincipal = CompilationTester.compile(
      List.of(new SecurityAnnotationProcessor(), new WebProcessor()),
      SourceFile.of("bad.PublicPrincipalController", """
        package bad;

        import io.iridium4j.security.annotation.Public;
        import io.iridium4j.security.model.SecurityPrincipal;
        import io.iridium4j.web.controller.RestController;
        import io.iridium4j.web.controller.mapping.GET;
        import io.iridium4j.web.response.Response;

        @RestController("/pub")
        public final class PublicPrincipalController {
          @Public
          @GET("/bad")
          public Response<String> bad(final SecurityPrincipal principal) {
            return Response.ok(principal.subject());
          }
        }
        """)
    )) {
      publicPrincipal.assertFailed().assertErrorContaining("cannot declare a non-optional SecurityPrincipal");
    }

    // 5. @SecurityPolicy with abstract class
    try (CompilationResult abstractPolicy = CompilationTester.compile(
      List.of(new SecurityAnnotationProcessor(), new WebProcessor()),
      SourceFile.of("bad.AbstractPolicy", """
        package bad;

        import io.iridium4j.security.spi.AccessPolicy;

        public abstract class AbstractPolicy implements AccessPolicy {
        }
        """),
      SourceFile.of("bad.AbstractPolicyController", """
        package bad;

        import io.iridium4j.security.annotation.SecurityPolicy;
        import io.iridium4j.web.controller.RestController;
        import io.iridium4j.web.controller.mapping.GET;
        import io.iridium4j.web.response.Response;

        @RestController("/abs")
        public final class AbstractPolicyController {
          @SecurityPolicy(AbstractPolicy.class)
          @GET("/bad")
          public Response<String> bad() {
            return Response.ok("nope");
          }
        }
        """)
    )) {
      abstractPolicy.assertFailed().assertErrorContaining("must be a concrete class");
    }
  }

  @Test
  void supportsAliasForOverridesOnComposedSecurityHeadersStereotype() throws Exception {
    try (CompilationResult result = CompilationTester.compile(
      List.of(new SecurityAnnotationProcessor(), new WebProcessor()),
      SourceFile.of("app.StrictFrame", """
        package app;

        import io.iridium4j.codegen.AliasFor;
        import io.iridium4j.security.annotation.Public;
        import io.iridium4j.security.annotation.SecurityHeaders;
        import java.lang.annotation.ElementType;
        import java.lang.annotation.Retention;
        import java.lang.annotation.RetentionPolicy;
        import java.lang.annotation.Target;

        @Public
        @SecurityHeaders(contentSecurityPolicy = "default-src 'none'")
        @Target({ ElementType.TYPE, ElementType.METHOD })
        @Retention(RetentionPolicy.CLASS)
        public @interface StrictFrame {
          @AliasFor(annotation = SecurityHeaders.class, attribute = "frameOptions")
          String frame() default "DENY";
        }
        """),
      SourceFile.of("app.DocsController", """
        package app;

        import io.iridium4j.web.controller.RestController;
        import io.iridium4j.web.controller.mapping.GET;
        import io.iridium4j.web.response.Response;

        @RestController("/docs")
        public final class DocsController {
          @StrictFrame(frame = "SAMEORIGIN")
          @GET("/index")
          public Response<String> index() {
            return Response.ok("docs");
          }
        }
        """)
    )) {
      result.assertSucceeded();
      final List<WebRegistrar> registrars = result.loadServices(WebRegistrar.class);
      final Object controller = result.loadClass("app.DocsController").getDeclaredConstructor().newInstance();

      final BeanPool pool = BeanPool.create();
      final SecurityConfig config = SecurityConfig.defaults();
      pool.put("securityConfig", config);
      pool.put("securityHeaderApplier", new SecurityHeaderApplier(config));
      pool.put("docsController", controller);

      final Router router = new Router();
      registrars.getFirst().register(router, pool);
      HttpTestClient.mock(router).get("/docs/index").send()
        .expectOk()
        .expectBodyContains("docs")
        .expectHeader("Content-Security-Policy", "default-src 'none'")
        .expectHeader("X-Frame-Options", "SAMEORIGIN");
    }
  }

  @SuppressWarnings({ "unchecked", "rawtypes" })
  private EnumRoleIndex<?> createIndex(final Class<? extends Enum<?>> roleEnum) {
    return EnumRoleIndex.of((Class) roleEnum);
  }

  private HttpTestClient buildClient(
    final WebRegistrar registrar,
    final SecurityConfig config,
    final Authenticator authenticator,
    final Object adminController,
    final Object openController,
    final AccessPolicy tenantPolicy
  ) {
    final BeanPool pool = BeanPool.create();
    pool.put("securityConfig", config);
    pool.put("defaultFailureHandler", new DefaultFailureHandler());
    pool.put("securityHeaderApplier", new SecurityHeaderApplier(config));
    pool.put("securityEnforcer", new SecurityEnforcer(
      config,
      List.of(authenticator),
      List.of(new DefaultFailureHandler())
    ));
    pool.put("adminController", adminController);
    pool.put("openController", openController);
    pool.put("tenantPolicy", tenantPolicy);

    final Router router = new Router();
    registrar.register(router, pool);
    return HttpTestClient.mock(router);
  }
}
