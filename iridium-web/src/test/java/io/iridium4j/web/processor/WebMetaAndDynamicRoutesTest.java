package io.iridium4j.web.processor;

import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.Processor;
import io.iridium4j.codegen.test.CompilationResult;
import io.iridium4j.codegen.test.CompilationTester;
import io.iridium4j.codegen.test.SourceFile;
import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.web.http.HttpClients;
import io.iridium4j.web.router.RoutePaths;
import io.iridium4j.web.router.Router;
import io.iridium4j.web.test.HttpTestClient;
import io.iridium4j.web.webserver.WebRegistrar;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class WebMetaAndDynamicRoutesTest {

  @Test
  void compilesComposedAnnotationsMultiRoundControllersConditionalAndDynamicRoutes() throws Exception {
    final Processor roundTwoEmitter = new Processor() {
      private boolean emitted;

      @Override
      public Set<String> getSupportedAnnotationTypes() {
        return Set.of("*");
      }

      @Override
      protected void process(final Processing processing) {
        if (this.emitted) {
          return;
        }
        this.emitted = true;
        try (Writer writer = processing.filer().createSourceFile("app.GeneratedController").openWriter()) {
          writer.write("""
            package app;

            import io.iridium4j.web.controller.RestController;
            import io.iridium4j.web.controller.mapping.GET;
            import io.iridium4j.web.response.Response;

            @RestController("/generated")
            public final class GeneratedController {
              @GET("/ping")
              public Response<String> ping() {
                return Response.ok("from-round-2");
              }
            }
            """);
        } catch (final IOException failure) {
          throw new UncheckedIOException(failure);
        }
      }
    };

    try (CompilationResult result = CompilationTester.compile(
      List.of(roundTwoEmitter, new WebProcessor()),
      SourceFile.of("app.ApiEndpoint", """
        package app;

        import io.iridium4j.codegen.AliasFor;
        import io.iridium4j.web.controller.RestController;
        import java.lang.annotation.ElementType;
        import java.lang.annotation.Retention;
        import java.lang.annotation.RetentionPolicy;
        import java.lang.annotation.Target;

        @RestController
        @Target(ElementType.TYPE)
        @Retention(RetentionPolicy.CLASS)
        public @interface ApiEndpoint {
          @AliasFor(annotation = RestController.class, attribute = "value")
          String prefix() default "";
        }
        """),
      SourceFile.of("app.Fetch", """
        package app;

        import io.iridium4j.codegen.AliasFor;
        import io.iridium4j.web.controller.mapping.GET;
        import java.lang.annotation.ElementType;
        import java.lang.annotation.Retention;
        import java.lang.annotation.RetentionPolicy;
        import java.lang.annotation.Target;

        @GET
        @Target(ElementType.METHOD)
        @Retention(RetentionPolicy.CLASS)
        public @interface Fetch {
          @AliasFor(annotation = GET.class, attribute = "value")
          String path() default "";
        }
        """),
      SourceFile.of("app.TenantHeader", """
        package app;

        import io.iridium4j.codegen.AliasFor;
        import io.iridium4j.web.controller.parameter.RequestHeader;
        import java.lang.annotation.ElementType;
        import java.lang.annotation.Retention;
        import java.lang.annotation.RetentionPolicy;
        import java.lang.annotation.Target;

        @RequestHeader(value = "X-Tenant", defaultValue = "public")
        @Target(ElementType.PARAMETER)
        @Retention(RetentionPolicy.CLASS)
        public @interface TenantHeader {
          @AliasFor(annotation = RequestHeader.class, attribute = "defaultValue")
          String fallback() default "public";
        }
        """),
      SourceFile.of("app.FeatureController", """
        package app;

        import io.iridium4j.core.condition.RequiresProperty;
        import io.iridium4j.web.response.Response;

        @ApiEndpoint(prefix = "${app.feature.path:/feature}")
        @RequiresProperty(name = "app.feature.enabled", havingValue = "true", matchIfMissing = true)
        public final class FeatureController {

          @Fetch(path = "/info")
          public Response<String> info(@TenantHeader(fallback = "default-tenant") final String tenant) {
            return Response.ok("info:" + tenant);
          }

          @Fetch(path = "/beta")
          @RequiresProperty(name = "app.feature.beta", havingValue = "true")
          public Response<String> beta() {
            return Response.ok("beta");
          }
        }
        """)
    )) {
      result.assertSucceeded();

      final String generated = result.readGeneratedSourceByName("WebRegistrarGenerated");
      assertFalse(generated.contains("date = \""), generated);
      assertTrue(generated.contains("RoutePaths.resolve("), generated);
      assertTrue(generated.contains("BeanConditions.matchesProperty("), generated);
      assertTrue(generated.contains("/generated/ping"), generated);

      final List<WebRegistrar> registrars = result.loadServices(WebRegistrar.class);
      assertEquals(1, registrars.size());
      final WebRegistrar registrar = registrars.getFirst();

      final Object feature = result.loadClass("app.FeatureController").getDeclaredConstructor().newInstance();
      final Object round2 = result.loadClass("app.GeneratedController").getDeclaredConstructor().newInstance();

      final BeanPool pool = BeanPool.create();
      pool.put("featureController", feature);
      pool.put("generatedController", round2);

      final Router router = new Router();
      registrar.register(router, pool);
      final HttpTestClient client = HttpTestClient.mock(router);

      client.get("/generated/ping").send().expectOk().expectBodyContains("from-round-2");
      client.get("/feature/info").send().expectOk().expectBodyContains("info:default-tenant");
      client.get("/feature/info").header("X-Tenant", "acme").send().expectOk().expectBodyContains("info:acme");
      client.get("/feature/beta").send().expectStatus(404);
    }
  }

  @Test
  void compilesComposedHttpClientWithVerbAnnotationsAndPlaceholderUrl() {
    try (CompilationResult result = CompilationTester.compile(
      new HttpClientProcessor(),
      SourceFile.of("app.ExternalService", """
        package app;

        import io.iridium4j.codegen.AliasFor;
        import io.iridium4j.web.http.HttpClient;
        import java.lang.annotation.ElementType;
        import java.lang.annotation.Retention;
        import java.lang.annotation.RetentionPolicy;
        import java.lang.annotation.Target;

        @HttpClient(url = "")
        @Target(ElementType.TYPE)
        @Retention(RetentionPolicy.CLASS)
        public @interface ExternalService {
          @AliasFor(annotation = HttpClient.class, attribute = "url")
          String baseUrl();
        }
        """),
      SourceFile.of("app.CatalogClient", """
        package app;

        import io.iridium4j.web.controller.mapping.GET;
        import io.iridium4j.web.controller.mapping.POST;
        import io.iridium4j.web.controller.parameter.PathVariable;
        import io.iridium4j.web.controller.parameter.RequestBody;

        @ExternalService(baseUrl = "${catalog.url:http://catalog.local}")
        public interface CatalogClient {
          @GET("/items/{id}")
          String find(@PathVariable("id") String id);

          @POST("/items")
          String create(@RequestBody String body);
        }
        """)
    )) {
      result.assertSucceeded();
      final String generated = result.readGeneratedFile("app/CatalogClientClient.java");
      assertFalse(generated.contains("date = \""), generated);
      assertTrue(generated.contains("HttpClients.exchange(\"${catalog.url:http://catalog.local}\", \"GET\""), generated);
      assertTrue(generated.contains("HttpClients.exchange(\"${catalog.url:http://catalog.local}\", \"POST\""), generated);
    }

    assertEquals("http://catalog.local", HttpClients.resolveBaseUrl("${catalog.url:http://catalog.local}"));
    assertEquals("http://plain.local", HttpClients.resolveBaseUrl("http://plain.local"));
  }

  @Test
  void routePathsResolvesNormalizesAndRejectsUnsafePaths() {
    final BeanPool pool = BeanPool.create();
    assertEquals("/api-docs", RoutePaths.resolve(pool, "${iridium.openapi.path:/api-docs}", ""));
    assertEquals("/api-docs/openapi.json", RoutePaths.resolve(pool, "${iridium.openapi.path:/api-docs}", "/openapi.json"));
    assertEquals("/internal/docs/openapi.json", RoutePaths.resolve(pool, "internal/docs/", "/openapi.json"));

    final List<String> unsafe = List.of(
      "/docs'alert(1)",
      "/docs\"bad",
      "/docs`bad",
      "/docs\\escape",
      "/docs<script>",
      "/docs>bad",
      "/docs\r\nHeader: x",
      "/docs with space",
      "/docs?query=1",
      "/docs#frag",
      "/../secret",
      "/docs//double"
    );
    for (final String path : unsafe) {
      assertThrows(IllegalArgumentException.class, () -> RoutePaths.resolve(pool, path), "Expected rejection for: " + path);
    }
  }
}
