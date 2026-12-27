package io.iridium4j.config;

import io.iridium4j.core.context.ApplicationContext;
import io.iridium4j.ws.client.WebSocketEndpointResolver;
import io.iridium4j.ws.server.WebSocketServerLifecycle;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class WebSocketConfigTest {

  @Test
  void resolvesDefaultsAndDependentComponentsFromApplicationContext() {
    try (ApplicationContext context = ApplicationContext.builder().lifecycles(false).start()) {
      final WebSocketConfig config = context.get(WebSocketConfig.class);
      assertEquals("0.0.0.0", config.host());
      assertEquals(8081, config.port());
      assertEquals(8081, config.configuredPort());
      assertEquals(65_536, config.maxFrameSize());
      assertNull(config.clientUrl());
      assertEquals("ws://127.0.0.1:8081", config.baseUrl());

      assertTrue(context.find(WebSocketEndpointResolver.class).isPresent());
      assertTrue(context.find(WebSocketServerLifecycle.class).isPresent());
    }
  }

  @Test
  void bindsPropertiesClampsMaxFrameSizeAndTracksRuntimePort() {
    try (ApplicationContext context = ApplicationContext.builder()
        .lifecycles(false)
        .property("iridium.ws.host", "127.0.0.1")
        .property("iridium.ws.port", "0")
        .property("iridium.ws.max-frame-size", "256")
        .property("iridium.ws.client.url", "ws://example.com:9000/chat")
        .start()) {
      final WebSocketConfig config = context.get(WebSocketConfig.class);
      assertEquals("127.0.0.1", config.host());
      assertEquals(0, config.configuredPort());
      assertEquals(0, config.port());
      assertEquals(WebSocketConfig.MIN_MAX_FRAME_SIZE, config.maxFrameSize());
      assertEquals("ws://example.com:9000/chat", config.clientUrl());

      config.bindPort(45679);
      assertEquals(45679, config.port());
      assertEquals(0, config.configuredPort());
      assertEquals("ws://127.0.0.1:45679", config.baseUrl());

      config.bindPort(-1);
      assertEquals(0, config.port());

      config.bindPort(45680);
      config.resetPort();
      assertEquals(0, config.port());
    }

    assertEquals(1024, new WebSocketConfig("0.0.0.0", 8081, 0, null).maxFrameSize());
    assertEquals(1024, new WebSocketConfig("0.0.0.0", 8081, -1, null).maxFrameSize());
    assertEquals(65_536, new WebSocketConfig("0.0.0.0", 8081, 65_536, null).maxFrameSize());
    assertEquals(131_072, new WebSocketConfig("0.0.0.0", 8081, 131_072, null).maxFrameSize());

    final WebSocketConfig a = new WebSocketConfig("127.0.0.1", 8081, 65_536, null);
    final WebSocketConfig b = new WebSocketConfig("127.0.0.1", 8081, 65_536, null);
    final WebSocketConfig c = new WebSocketConfig("127.0.0.1", 9091, 65_536, null);
    assertEquals(a, b);
    assertEquals(a.hashCode(), b.hashCode());
    assertNotEquals(a, c);
    assertTrue(a.toString().contains("8081"));
  }
}
