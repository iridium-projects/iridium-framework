package io.iridium4j.web.test;

import io.iridium4j.web.config.WebServerConfig;
import io.iridium4j.web.response.Response;
import io.iridium4j.web.router.Router;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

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

    final HttpTestResponse notFound = client.get("/missing").send().expectNotFound();
    assertThrows(AssertionError.class, notFound::expectOk);
  }

  @Test
  void liveClientReadsUpdatedBoundPortFromWebServerConfig() {
    final WebServerConfig config = new WebServerConfig("0.0.0.0", 0, false);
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
