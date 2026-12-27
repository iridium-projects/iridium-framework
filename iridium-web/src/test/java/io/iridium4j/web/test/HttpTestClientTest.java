package io.iridium4j.web.test;

import io.iridium4j.web.config.WebServerConfig;
import io.iridium4j.web.response.Response;
import io.iridium4j.web.router.Router;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

final class HttpTestClientTest {

  @Test
  void dispatchesRequestsInProcessViaRouter() {
    final Router router = new Router();
    router.register("GET", "/hello/{name}", request -> Response.ok()
      .header("X-Greeting", "yes")
      .body("Hello, " + request.pathVariable("name") + "!"));
    router.register("POST", "/echo", request -> Response.status(201)
      .body(new String(request.body(), StandardCharsets.UTF_8)));
    router.register("POST", "/logout", request -> Response.noContent()
      .cookie("sid=; Max-Age=0; Path=/")
      .cookie("csrf=; Max-Age=0; Path=/")
      .build());

    final HttpTestClient client = HttpTestClient.mock(router);
    client.get("/hello/Iridium")
      .send()
      .expectOk()
      .expectHeader("X-Greeting", "yes")
      .expectBodyContains("Hello, Iridium!");

    client.post("/echo")
      .text("payload")
      .send()
      .expectCreated()
      .expectBodyContains("payload");

    final HttpTestResponse logout = client.post("/logout").send().expectNoContent();
    assertEquals(
      List.of("sid=; Max-Age=0; Path=/", "csrf=; Max-Age=0; Path=/"),
      logout.headerValues("Set-Cookie")
    );

    final HttpTestResponse notFound = client.get("/missing").send().expectNotFound();
    assertThrows(AssertionError.class, notFound::expectOk);
  }

  @Test
  void mockPreservesMultipleSetCookieHeadersThroughMiddleware() {
    final Router router = new Router();
    router.use((request, next) -> next.proceed().withHeader("X-Wrapped", "1"), 0);
    router.register("POST", "/cookies", request -> Response.ok()
      .header("Set-Cookie", "a=1")
      .header("Set-Cookie", "b=2")
      .body("ok"));

    final HttpTestResponse response = HttpTestClient.mock(router)
      .post("/cookies")
      .send()
      .expectOk()
      .expectHeader("X-Wrapped", "1");

    assertEquals(List.of("a=1", "b=2"), response.headerValues("Set-Cookie"));
  }

  @Test
  void liveClientReadsUpdatedBoundPortFromWebServerConfig() {
    final WebServerConfig config = WebServerConfig.of("0.0.0.0", 0, false);
    final HttpTestClient client = HttpTestClient.live(config);
    assertEquals("http://127.0.0.1:0", client.baseUrl());

    config.bindPort(43210);
    assertEquals(43210, config.port());
    assertEquals(0, config.configuredPort());
    assertEquals("http://127.0.0.1:43210", client.baseUrl());

    config.resetPort();
    assertEquals(0, config.port());
  }
}
