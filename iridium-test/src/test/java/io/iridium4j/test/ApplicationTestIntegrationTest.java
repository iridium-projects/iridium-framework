package io.iridium4j.test;

import io.iridium4j.config.test.TestProperty;
import io.iridium4j.core.context.ApplicationContext;
import io.iridium4j.event.test.EventRecorder;
import io.iridium4j.event.test.EventTest;
import io.iridium4j.test.fixture.SampleConfig;
import io.iridium4j.test.fixture.SampleEvent;
import io.iridium4j.test.fixture.SampleService;
import io.iridium4j.web.router.Router;
import io.iridium4j.web.test.HttpTestClient;
import io.iridium4j.web.test.WebEnvironment;
import io.iridium4j.web.test.WebTest;
import io.iridium4j.ws.test.WebSocketEnvironment;
import io.iridium4j.ws.test.WebSocketTest;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

@ApplicationTest(properties = "sample.greeting=welcome")
@WebTest(WebEnvironment.MOCK)
@WebSocketTest(WebSocketEnvironment.NONE)
@EventTest(sync = true)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
final class ApplicationTestIntegrationTest {

  @InjectBean
  private ApplicationContext context;

  @InjectBean
  private HttpTestClient http;

  @InjectBean
  private EventRecorder events;

  @InjectBean
  private SampleConfig config;

  @Test
  @Order(1)
  void injectsBeansDispatchesMockHttpAndRecordsSyncEvents(
      final SampleService service,
      final Router router
  ) {
    assertNotNull(this.context);
    assertSame(service, this.context.get(SampleService.class));
    assertNotNull(router);
    assertEquals("welcome", this.config.greeting());

    this.http.get("/sample/greet/Ada")
        .send()
        .expectOk()
        .expectBodyContains("welcome, Ada!");

    final SampleEvent recorded = this.events.assertPublished(
        SampleEvent.class,
        event -> "welcome, Ada!".equals(event.message())
    );
    assertEquals("welcome, Ada!", recorded.message());
  }

  @Test
  @Order(2)
  void resetsEventRecorderBetweenPerClassTests() {
    this.events.assertNotPublished(SampleEvent.class);

    this.http.get("/sample/greet/Grace")
        .send()
        .expectOk()
        .expectBodyContains("welcome, Grace!");

    assertEquals(1, this.events.count(SampleEvent.class));
  }

  @Test
  @Order(3)
  @TestProperty(key = "sample.greeting", value = "ahoy")
  void methodLevelTestPropertyOverridesClassProperty() {
    assertEquals("ahoy", this.config.greeting());

    this.http.get("/sample/greet/Pirate")
        .send()
        .expectOk()
        .expectBodyContains("ahoy, Pirate!");
  }
}
