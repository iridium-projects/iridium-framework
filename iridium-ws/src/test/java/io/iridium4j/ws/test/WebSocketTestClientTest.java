package io.iridium4j.ws.test;

import io.iridium4j.config.WebSocketConfig;
import io.iridium4j.ws.client.WebSocketEndpointResolver;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class WebSocketTestClientTest {

  @Test
  void clientAndResolverReadUpdatedBoundPortFromWebSocketConfig() {
    final WebSocketConfig config = new WebSocketConfig("0.0.0.0", 0, 65_536, null);
    final WebSocketTestClient client = new WebSocketTestClient(config);
    final WebSocketEndpointResolver resolver = new WebSocketEndpointResolver(config);

    assertEquals("ws://127.0.0.1:0", client.baseUrl());

    config.bindPort(45679);
    assertEquals(45679, config.port());
    assertEquals(0, config.configuredPort());
    assertEquals("ws://127.0.0.1:45679", client.baseUrl());
    assertEquals(45679, resolver.resolve(null).port());

    config.resetPort();
    assertEquals(0, config.port());
  }
}
