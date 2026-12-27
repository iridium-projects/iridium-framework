package io.iridium4j.web.processor;

import io.iridium4j.codegen.test.CompilationResult;
import io.iridium4j.codegen.test.CompilationTester;
import io.iridium4j.codegen.test.SourceFile;
import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.web.middleware.MiddlewareHandler;
import io.iridium4j.web.router.Router;
import io.iridium4j.web.test.HttpTestClient;
import io.iridium4j.web.webserver.WebRegistrar;
import org.junit.jupiter.api.Test;

import javax.annotation.processing.Filer;
import javax.annotation.processing.Messager;
import javax.annotation.processing.ProcessingEnvironment;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.TypeElement;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import javax.tools.Diagnostic;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

final class WebProcessorTest {

  @Test
  void processesAndFinishes() {
    final WebProcessor processor = new WebProcessor();
    processor.init(environment());
    assertEquals(SourceVersion.latestSupported(), processor.getSupportedSourceVersion());
    assertEquals(Set.of("*"), processor.getSupportedAnnotationTypes());

    final RoundEnvironment idle = mock(RoundEnvironment.class);
    when(idle.processingOver()).thenAnswer(invocation -> false);
    when(idle.getRootElements()).thenAnswer(invocation -> Set.of());
    assertFalse(processor.process(Set.<TypeElement>of(), idle));

    final RoundEnvironment done = mock(RoundEnvironment.class);
    when(done.processingOver()).thenAnswer(invocation -> true);
    assertFalse(processor.process(Set.<TypeElement>of(), done));
  }

  @Test
  void rejectsDuplicateCanonicalRoutesAndInvalidMiddlewareDeclarations() {
    try (CompilationResult duplicates = CompilationTester.compile(
      new WebProcessor(),
      SourceFile.of("app.FirstController", """
        package app;

        import io.iridium4j.web.controller.RestController;
        import io.iridium4j.web.controller.mapping.GET;
        import io.iridium4j.web.controller.parameter.PathVariable;
        import io.iridium4j.web.response.Response;

        @RestController("/users")
        public final class FirstController {
          @GET("/{id}")
          public Response<String> byId(@PathVariable("id") final String id) {
            return Response.ok(id);
          }
        }
        """),
      SourceFile.of("app.SecondController", """
        package app;

        import io.iridium4j.web.controller.RestController;
        import io.iridium4j.web.controller.mapping.GET;
        import io.iridium4j.web.controller.parameter.PathVariable;
        import io.iridium4j.web.response.Response;

        @RestController("/users")
        public final class SecondController {
          @GET("/{userId}")
          public Response<String> byUserId(@PathVariable("userId") final String userId) {
            return Response.ok(userId);
          }
        }
        """)
    )) {
      duplicates.assertFailed().assertErrorContaining("Duplicate route");
    }

    try (CompilationResult badMiddleware = CompilationTester.compile(
      new WebProcessor(),
      SourceFile.of("app.BadMiddleware", """
        package app;

        import io.iridium4j.core.component.Middleware;

        @Middleware
        public final class BadMiddleware {
        }
        """)
    )) {
      badMiddleware.assertFailed().assertErrorContaining("must implement MiddlewareHandler");
    }

    try (CompilationResult twoBodies = CompilationTester.compile(
      new WebProcessor(),
      SourceFile.of("app.TwoBodiesController", """
        package app;

        import io.iridium4j.web.controller.RestController;
        import io.iridium4j.web.controller.mapping.POST;
        import io.iridium4j.web.response.Response;

        @RestController("/items")
        public final class TwoBodiesController {
          @POST
          public Response<String> create(final String a, final String b) {
            return Response.ok(a + b);
          }
        }
        """)
    )) {
      twoBodies.assertFailed().assertErrorContaining("Only one request body parameter is allowed");
    }
  }

  @Test
  void emitsCompileTimeWarningsForNonBlockingClientScalarValidAndMissingValidEscapeHtml() {
    try (CompilationResult result = CompilationTester.compile(
      new WebProcessor(),
      SourceFile.of("app.UpstreamClient", """
        package app;

        import io.iridium4j.web.http.HttpClient;
        import io.iridium4j.web.http.RequestMapping;

        @HttpClient(value = "upstream", url = "http://upstream.test")
        public interface UpstreamClient {
          @RequestMapping("/ping")
          String ping();
        }
        """),
      SourceFile.of("app.HtmlNote", """
        package app;

        import io.iridium4j.validation.annotation.EscapeHtml;

        public record HtmlNote(@EscapeHtml String text) {
        }
        """),
      SourceFile.of("app.WarningController", """
        package app;

        import io.iridium4j.validation.Valid;
        import io.iridium4j.web.controller.RestController;
        import io.iridium4j.web.controller.mapping.GET;
        import io.iridium4j.web.controller.mapping.POST;
        import io.iridium4j.web.controller.parameter.RequestParam;
        import io.iridium4j.web.response.Response;

        @RestController("/warn")
        public final class WarningController {
          private final UpstreamClient upstream;

          public WarningController(final UpstreamClient upstream) {
            this.upstream = upstream;
          }

          @GET("/call")
          public Response<String> call(@Valid @RequestParam("name") final String name) {
            return Response.ok(this.upstream.ping() + name);
          }

          @POST("/note")
          public Response<String> note(final HtmlNote note) {
            return Response.ok(note.text());
          }
        }
        """)
    )) {
      result.assertSucceeded();
      final var warnings = result.diagnostics().stream()
        .filter(d -> d.getKind() == Diagnostic.Kind.WARNING)
        .map(d -> d.getMessage(Locale.ROOT))
        .toList();
      assertTrue(warnings.stream().anyMatch(msg -> msg.contains("@Blocking")), () -> "Expected @Blocking warning: " + warnings);
      assertTrue(warnings.stream().anyMatch(msg -> msg.contains("@Valid")), () -> "Expected @Valid scalar warning: " + warnings);
      assertTrue(warnings.stream().anyMatch(msg -> msg.contains("@EscapeHtml")), () -> "Expected @EscapeHtml warning: " + warnings);
    }
  }

  @Test
  void compilesAndExecutesBindingsContentTypeEnforcementAndMiddlewareDiscovery() throws Exception {
    try (CompilationResult result = CompilationTester.compile(
      new WebProcessor(),
      SourceFile.of("app.Item", """
        package app;

        public record Item(String name) {
        }
        """),
      SourceFile.of("app.Status", """
        package app;

        public enum Status {
          IN_PROGRESS,
          DONE
        }
        """),
      SourceFile.of("app.AuditMiddleware", """
        package app;

        import io.iridium4j.core.component.Component;
        import io.iridium4j.web.middleware.MiddlewareHandler;
        import io.iridium4j.web.response.Response;
        import io.iridium4j.web.router.Request;

        @Component
        public final class AuditMiddleware implements MiddlewareHandler {
          @Override
          public Response<?> handle(final Request request, final Next next) throws Exception {
            return next.proceed().withHeader("X-Audit", "ok");
          }
        }
        """),
      SourceFile.of("app.MiddlewareFactory", """
        package app;

        import io.iridium4j.core.bean.Bean;
        import io.iridium4j.core.component.Component;
        import io.iridium4j.core.component.Middleware;
        import io.iridium4j.web.middleware.MiddlewareHandler;

        @Component
        public final class MiddlewareFactory {
          @Bean
          @Middleware(priority = -5)
          public MiddlewareHandler authMiddleware() {
            return (request, next) -> next.proceed().withHeader("X-Auth", "checked");
          }
        }
        """),
      SourceFile.of("app.ApiContainer", """
        package app;

        import io.iridium4j.web.controller.RestController;
        import io.iridium4j.web.controller.mapping.GET;
        import io.iridium4j.web.controller.mapping.POST;
        import io.iridium4j.web.controller.parameter.PathVariable;
        import io.iridium4j.web.controller.parameter.RequestBody;
        import io.iridium4j.web.controller.parameter.RequestParam;
        import io.iridium4j.web.response.Response;

        import java.math.BigDecimal;
        import java.time.LocalDate;
        import java.util.List;
        import java.util.Optional;
        import java.util.UUID;

        public final class ApiContainer {
          @RestController("/api")
          public static final class ItemsController {
            @POST("/items")
            public Response<String> create(final Item item) {
              return Response.status(201).body(item.name());
            }

            @POST("/batch")
            public Response<String> batch(@RequestBody final List<Item> items) {
              return Response.ok(String.valueOf(items.size()) + ":" + items.getFirst().name());
            }

            @POST("/text")
            public Response<String> text(@RequestBody final String body) {
              return Response.ok(body);
            }

            @GET("/typed/{id}")
            public Response<String> typed(
              @PathVariable("id") final UUID id,
              @RequestParam("date") final LocalDate date,
              @RequestParam("status") final Status status,
              @RequestParam(value = "flag", defaultValue = "false") final boolean flag,
              @RequestParam("amount") final Optional<BigDecimal> amount,
              @RequestParam(value = "page", required = false) final Integer page
            ) {
              return Response.ok(id + "|" + date + "|" + status + "|" + flag + "|" + amount.orElse(BigDecimal.ZERO) + "|" + page);
            }
          }
        }
        """)
    )) {
      result.assertSucceeded();

      final Path serviceFile = result.classesDir()
        .resolve("META-INF/services/io.iridium4j.web.webserver.WebRegistrar");
      assertTrue(Files.exists(serviceFile), "WebRegistrar service file missing");
      final String registrarClass = Files.readString(serviceFile).trim();
      final String generatedSource = result.readGeneratedFile(registrarClass.replace('.', '/') + ".java");
      assertTrue(generatedSource.contains("router.useRegistered(pool.get(\"authMiddleware\"), false, -5)"));
      assertTrue(generatedSource.contains("router.useRegistered(pool.get(\"auditMiddleware\"), false, 0)"));
      assertTrue(generatedSource.contains("GenericTypes.parameterized(List.class, Item.class)"));

      final WebRegistrar registrar = (WebRegistrar) result.loadClass(registrarClass).getDeclaredConstructor().newInstance();
      final Class<?> controllerClass = result.loadClass("app.ApiContainer$ItemsController");
      final Object controller = controllerClass.getDeclaredConstructor().newInstance();
      final MiddlewareHandler audit = (MiddlewareHandler) result.loadClass("app.AuditMiddleware").getDeclaredConstructor().newInstance();
      final MiddlewareHandler auth = (request, next) -> next.proceed().withHeader("X-Auth", "checked");

      final BeanPool pool = BeanPool.create();
      pool.put("itemsController", controller);
      pool.put("auditMiddleware", audit);
      pool.put("authMiddleware", auth);

      final Router router = new Router();
      registrar.register(router, pool);
      final HttpTestClient client = HttpTestClient.mock(router);

      // Unannotated JSON body requires application/json -> 415 on text/plain or missing Content-Type
      client.post("/api/items").text("{\"name\":\"note\"}").send().expectStatus(415);
      client.post("/api/items").bytes("{\"name\":\"note\"}".getBytes()).send().expectStatus(415);
      client.post("/api/items").contentType("application/json").bytes("{\"name\":\"note\"}".getBytes()).send()
        .expectCreated()
        .expectHeader("X-Auth", "checked")
        .expectHeader("X-Audit", "ok")
        .expectBodyContains("note");
      client.post("/api/items").contentType("application/vnd.custom+json; charset=utf-8").bytes("{\"name\":\"vnd\"}".getBytes()).send()
        .expectCreated()
        .expectBodyContains("vnd");
      client.post("/api/items").send().expectBadRequest();

      // Text body still allows text/plain
      client.post("/api/text").text("hello").send().expectOk().expectBodyContains("hello");

      // Generic List<Item> body deserializes typed Item elements
      client.post("/api/batch").contentType("application/json").bytes("[{\"name\":\"first\"},{\"name\":\"second\"}]".getBytes()).send()
        .expectOk()
        .expectBodyContains("2:first");

      // Plain-text UUID, LocalDate, enum, strict boolean, Optional<BigDecimal>, required=false Integer
      client.get("/api/typed/550e8400-e29b-41d4-a716-446655440000")
        .query("date", "2026-01-15")
        .query("status", "in-progress")
        .query("flag", "yes")
        .query("amount", "12.50")
        .send()
        .expectOk()
        .expectBodyContains("550e8400-e29b-41d4-a716-446655440000|2026-01-15|IN_PROGRESS|true|12.50|null");

      // Absent Optional and required=false skip conversion cleanly
      client.get("/api/typed/550e8400-e29b-41d4-a716-446655440000")
        .query("date", "2026-01-15")
        .query("status", "DONE")
        .send()
        .expectOk()
        .expectBodyContains("|DONE|false|0|null");

      // Malformed boolean, Optional BigDecimal, and required=false Integer return 400 (never 500)
      client.get("/api/typed/550e8400-e29b-41d4-a716-446655440000")
        .query("date", "2026-01-15")
        .query("status", "DONE")
        .query("flag", "maybe")
        .send()
        .expectBadRequest();
      client.get("/api/typed/550e8400-e29b-41d4-a716-446655440000")
        .query("date", "2026-01-15")
        .query("status", "DONE")
        .query("amount", "1e1000000")
        .send()
        .expectBadRequest();
      client.get("/api/typed/550e8400-e29b-41d4-a716-446655440000")
        .query("date", "2026-01-15")
        .query("status", "DONE")
        .query("page", "not-a-number")
        .send()
        .expectBadRequest();
    }
  }

  static ProcessingEnvironment environment() {
    final ProcessingEnvironment environment = mock(ProcessingEnvironment.class);
    when(environment.getElementUtils()).thenAnswer(invocation -> mock(Elements.class));
    when(environment.getTypeUtils()).thenAnswer(invocation -> mock(Types.class));
    when(environment.getFiler()).thenAnswer(invocation -> mock(Filer.class));
    when(environment.getMessager()).thenAnswer(invocation -> mock(Messager.class));
    when(environment.getLocale()).thenAnswer(invocation -> Locale.ROOT);
    when(environment.getOptions()).thenAnswer(invocation -> Map.of());
    when(environment.getSourceVersion()).thenAnswer(invocation -> SourceVersion.latestSupported());
    return environment;
  }
}
