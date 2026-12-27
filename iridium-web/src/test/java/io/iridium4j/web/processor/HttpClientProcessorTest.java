package io.iridium4j.web.processor;

import io.iridium4j.codegen.test.CompilationResult;
import io.iridium4j.codegen.test.CompilationTester;
import io.iridium4j.codegen.test.SourceFile;
import io.iridium4j.web.http.HttpClient;
import org.junit.jupiter.api.Test;

import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.element.TypeElement;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

final class HttpClientProcessorTest {

  @Test
  void processesAndFinishes() {
    final HttpClientProcessor processor = new HttpClientProcessor();
    processor.init(WebProcessorTest.environment());
    assertEquals(Set.of(HttpClient.class.getCanonicalName()), processor.getSupportedAnnotationTypes());

    final RoundEnvironment idle = mock(RoundEnvironment.class);
    when(idle.processingOver()).thenAnswer(invocation -> false);
    when(idle.getElementsAnnotatedWith(HttpClient.class)).thenAnswer(invocation -> Set.of());
    assertFalse(processor.process(Set.<TypeElement>of(), idle));

    final RoundEnvironment done = mock(RoundEnvironment.class);
    when(done.processingOver()).thenAnswer(invocation -> true);
    assertFalse(processor.process(Set.<TypeElement>of(), done));
  }

  @Test
  void generatesEncodedPathHeadersCookiesAndRejectsInvalidTemplates() {
    try (CompilationResult ok = CompilationTester.compile(
      new HttpClientProcessor(),
      SourceFile.of("app.UsersApi", """
        package app;

        import io.iridium4j.web.controller.parameter.CookieValue;
        import io.iridium4j.web.controller.parameter.PathVariable;
        import io.iridium4j.web.controller.parameter.RequestHeader;
        import io.iridium4j.web.controller.parameter.RequestParam;
        import io.iridium4j.web.http.HttpClient;
        import io.iridium4j.web.http.RequestMapping;
        import io.iridium4j.web.http.RequestMethod;

        import java.util.Optional;

        @HttpClient(value = "users", url = "http://api.example.test")
        public interface UsersApi {
          @RequestMapping(value = "/users/{id}", method = RequestMethod.GET)
          String fetch(
            @PathVariable("id") String id,
            @RequestParam("q") Optional<String> q,
            @RequestHeader("Authorization") String auth,
            @CookieValue("SID") Optional<String> sid
          );
        }
        """)
    )) {
      ok.assertSucceeded();
      final String generated = ok.readGeneratedFile("app/UsersApiClient.java");
      assertTrue(generated.contains("HttpClients.pathSegment(id)"));
      assertTrue(generated.contains("HttpClients.withQuery("));
      assertTrue(generated.contains("HttpClients.addHeader(_headers, \"Authorization\", auth)"));
      assertTrue(generated.contains("HttpClients.addCookie(_headers, \"SID\", sid)"));
      assertTrue(generated.contains("HttpClients.exchange(\"http://api.example.test\", \"GET\","));
      assertTrue(generated.contains("_headers"));
    }

    try (CompilationResult invalid = CompilationTester.compile(
      new HttpClientProcessor(),
      SourceFile.of("app.BadApi", """
        package app;

        import io.iridium4j.web.http.HttpClient;
        import io.iridium4j.web.http.RequestMapping;

        @HttpClient(value = "users", url = "http://api.example.test")
        public interface BadApi {
          @RequestMapping("/users /bad")
          String fetch();
        }
        """)
    )) {
      invalid.assertFailed().assertErrorContaining("whitespace or control characters");
    }
  }
}
