package io.iridium4j.web.config;

import io.iridium4j.core.context.ApplicationContext;
import io.iridium4j.web.webserver.WebServerLifecycle;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class WebServerConfigTest {

  @Test
  void resolvesDefaultsAndLifecycleFromApplicationContext() {
    try (ApplicationContext context = ApplicationContext.builder().lifecycles(false).start()) {
      final WebServerConfig config = context.get(WebServerConfig.class);
      assertEquals("0.0.0.0", config.host());
      assertEquals(8080, config.port());
      assertEquals(8080, config.configuredPort());
      assertFalse(config.offloadAll());
      assertEquals("http://127.0.0.1:8080", config.baseUrl());

      assertTrue(context.find(WebServerLifecycle.class).isPresent());
    }
  }

  @Test
  void bindsConfiguredPropertiesAndTracksRuntimePort() {
    try (ApplicationContext context = ApplicationContext.builder()
        .lifecycles(false)
        .property("iridium.server.host", "127.0.0.1")
        .property("iridium.server.port", "0")
        .property("iridium.server.offload-all", "true")
        .start()) {
      final WebServerConfig config = context.get(WebServerConfig.class);
      assertEquals("127.0.0.1", config.host());
      assertEquals(0, config.configuredPort());
      assertEquals(0, config.port());
      assertTrue(config.offloadAll());

      config.bindPort(45678);
      assertEquals(45678, config.port());
      assertEquals(0, config.configuredPort());
      assertEquals("http://127.0.0.1:45678", config.baseUrl());

      config.bindPort(-1);
      assertEquals(0, config.port());

      config.bindPort(45679);
      config.resetPort();
      assertEquals(0, config.port());
    }
  }

  @Test
  void resolvesWildcardAndBlankHostsToLoopbackInBaseUrl() {
    assertEquals("http://127.0.0.1:8080", new WebServerConfig("0.0.0.0", 8080, false).baseUrl());
    assertEquals("http://127.0.0.1:8080", new WebServerConfig("::", 8080, false).baseUrl());
    assertEquals("http://127.0.0.1:8080", new WebServerConfig("[::]", 8080, false).baseUrl());
    assertEquals("http://127.0.0.1:8080", new WebServerConfig("   ", 8080, false).baseUrl());
    assertEquals("http://localhost:9090", new WebServerConfig("localhost", 9090, false).baseUrl());

    final WebServerConfig a = new WebServerConfig("127.0.0.1", 8080, false);
    final WebServerConfig b = new WebServerConfig("127.0.0.1", 8080, false);
    final WebServerConfig c = new WebServerConfig("127.0.0.1", 9090, true);
    assertEquals(a, b);
    assertEquals(a.hashCode(), b.hashCode());
    assertNotEquals(a, c);
    assertTrue(a.toString().contains("8080"));
  }
}
