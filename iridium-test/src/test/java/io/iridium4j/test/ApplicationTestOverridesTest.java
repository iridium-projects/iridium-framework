package io.iridium4j.test;

import io.iridium4j.core.context.ApplicationContext;
import io.iridium4j.event.test.EventTest;
import io.iridium4j.test.fixture.SampleConfig;
import io.iridium4j.test.fixture.SampleRepository;
import io.iridium4j.test.fixture.SampleService;
import io.iridium4j.web.test.HttpTestClient;
import io.iridium4j.web.test.WebEnvironment;
import io.iridium4j.web.test.WebTest;
import io.iridium4j.ws.test.WebSocketEnvironment;
import io.iridium4j.ws.test.WebSocketTest;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

final class ApplicationTestOverridesTest {

  @Nested
  @ApplicationTest(lifecycle = TestLifecycle.PER_METHOD)
  @WebTest(WebEnvironment.MOCK)
  @WebSocketTest(WebSocketEnvironment.NONE)
  @EventTest(sync = true)
  final class MockBeanTests {

    @MockBean
    private SampleRepository repository;

    @InjectBean
    private HttpTestClient http;

    @Test
    void replacesBeanWithMockitoMockAcrossRouterAndService() {
      when(this.repository.suffix()).thenReturn("???");

      this.http.get("/sample/greet/Mock")
          .send()
          .expectOk()
          .expectBodyContains("hello, Mock???");

      verify(this.repository).suffix();
    }
  }

  @Nested
  @ApplicationTest
  @WebTest(WebEnvironment.NONE)
  @WebSocketTest(WebSocketEnvironment.NONE)
  @EventTest(sync = true)
  final class SpyAndTestBeanTests {

    @SpyBean
    private SampleRepository repository;

    @InjectBean
    private SampleService service;

    @InjectBean
    private ApplicationContext context;

    @TestBean
    static SampleConfig customConfig() {
      return new SampleConfig("custom");
    }

    @Test
    void appliesTestBeanAndSpyBeanWithoutStartingWebServer() {
      assertTrue(this.context.find(HttpTestClient.class).isEmpty());
      assertEquals("custom, Spy!", this.service.greet("Spy"));
      verify(this.repository).suffix();
    }
  }

  @Test
  void concurrentIsolatedContextsDoNotInterfere() {
    try (final ApplicationContext left = ApplicationContext.builder()
            .lifecycles(false)
            .property("sample.greeting", "left")
            .start();
        final ApplicationContext right = ApplicationContext.builder()
            .lifecycles(false)
            .property("sample.greeting", "right")
            .start()) {
      assertEquals("left, World!", left.get(SampleService.class).greet("World"));
      assertEquals("right, World!", right.get(SampleService.class).greet("World"));
    }
  }
}
