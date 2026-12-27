package io.iridium4j.ws.client;

import io.iridium4j.config.WebSocketConfig;
import io.iridium4j.core.context.ApplicationContext;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class WebSocketEndpointResolverTest {

  @Test
  void resolvesExplicitWsAndWssUrls() {
    try (ApplicationContext context = ApplicationContext.builder().lifecycles(false).start()) {
      final WebSocketEndpointResolver resolver = context.get(WebSocketEndpointResolver.class);

      final WebSocketTargetEndpoint wsDefault = resolver.resolve("ws://example.com/chat/?token=1");
      assertEquals("example.com", wsDefault.host());
      assertEquals(80, wsDefault.port());
      assertEquals("/chat", wsDefault.path());
      assertFalse(wsDefault.secure());

      final WebSocketTargetEndpoint wssDefault = resolver.resolve("wss://example.com");
      assertEquals("example.com", wssDefault.host());
      assertEquals(443, wssDefault.port());
      assertEquals("/", wssDefault.path());
      assertTrue(wssDefault.secure());

      final WebSocketTargetEndpoint explicitPort = resolver.resolve("wss://example.com:9443/stream/");
      assertEquals("example.com", explicitPort.host());
      assertEquals(9443, explicitPort.port());
      assertEquals("/stream", explicitPort.path());
      assertTrue(explicitPort.secure());
    }
  }

  @Test
  void usesConfiguredClientUrlWhenUrlIsNullOrBlank() {
    final WebSocketConfig config = new WebSocketConfig("0.0.0.0", 9999, 65_536, "wss://configured.example/ws/");
    final WebSocketEndpointResolver resolver = new WebSocketEndpointResolver(config);

    final WebSocketTargetEndpoint fromNull = resolver.resolve(null);
    assertEquals("configured.example", fromNull.host());
    assertEquals(443, fromNull.port());
    assertEquals("/ws", fromNull.path());
    assertTrue(fromNull.secure());

    final WebSocketTargetEndpoint fromBlank = resolver.resolve("   ");
    assertEquals("configured.example", fromBlank.host());
    assertEquals("/ws", fromBlank.path());

    final WebSocketTargetEndpoint overridden = resolver.resolve("ws://127.0.0.1:7070/override");
    assertEquals("127.0.0.1", overridden.host());
    assertEquals(7070, overridden.port());
    assertEquals("/override", overridden.path());
    assertFalse(overridden.secure());
  }

  @Test
  void fallsBackToConfiguredHostAndPortAndReplacesWildcards() {
    for (final String wildcard : new String[] { "0.0.0.0", "::", "[::]" }) {
      final WebSocketConfig config = new WebSocketConfig(wildcard, 9091, 65_536, "  ");
      final WebSocketTargetEndpoint endpoint = new WebSocketEndpointResolver(config).resolve(null);
      assertEquals("127.0.0.1", endpoint.host());
      assertEquals(9091, endpoint.port());
      assertEquals("/", endpoint.path());
      assertFalse(endpoint.secure());
    }
  }

  @Test
  void failsFastWhenPortIsUnboundAndResolvesOnceBound() {
    final WebSocketConfig config = new WebSocketConfig("127.0.0.1", 0, 65_536, null);
    final WebSocketEndpointResolver resolver = new WebSocketEndpointResolver(config);

    final IllegalStateException failure = assertThrows(IllegalStateException.class, () -> resolver.resolve(null));
    assertTrue(failure.getMessage().contains("not bound"));

    config.bindPort(45679);
    final WebSocketTargetEndpoint bound = resolver.resolve(null);
    assertEquals("127.0.0.1", bound.host());
    assertEquals(45679, bound.port());
    assertEquals("/", bound.path());
    assertFalse(bound.secure());
  }

  @Test
  void rejectsInvalidSchemeAndMissingHost() {
    final WebSocketEndpointResolver resolver = new WebSocketEndpointResolver(
        new WebSocketConfig("127.0.0.1", 8081, 65_536, null));
    assertThrows(IllegalArgumentException.class, () -> resolver.resolve("http://127.0.0.1:8080/chat"));
    assertThrows(IllegalArgumentException.class, () -> resolver.resolve("ws:///chat"));
  }
}
