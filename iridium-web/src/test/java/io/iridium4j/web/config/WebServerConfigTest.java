package io.iridium4j.web.config;

import io.iridium4j.core.context.ApplicationContext;
import io.iridium4j.web.webserver.WebServerLifecycle;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
      assertEquals(16_384, config.maxHeaderSize());
      assertEquals(100, config.maxHeaders());
      assertEquals(1_048_576L, config.maxBodySize());
      assertEquals(33_554_432L, config.maxBufferedBodyBytes());
      assertEquals(10_000, config.requestParseTimeoutMs());
      assertEquals(30_000, config.readTimeoutMs());
      assertEquals(30_000, config.writeTimeoutMs());
      assertEquals(60_000, config.idleTimeoutMs());
      assertEquals(1_024, config.maxConnections());
      assertEquals(30_000L, config.shutdownTimeoutMs());
      assertTrue(config.exitOnFatalError());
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
      .property("iridium.server.max-header-size", "8192")
      .property("iridium.server.max-headers", "50")
      .property("iridium.server.max-body-size", "2097152")
      .property("iridium.server.max-buffered-body-bytes", "8388608")
      .property("iridium.server.request-parse-timeout-ms", "5000")
      .property("iridium.server.read-timeout-ms", "15000")
      .property("iridium.server.write-timeout-ms", "15000")
      .property("iridium.server.idle-timeout-ms", "20000")
      .property("iridium.server.max-connections", "512")
      .property("iridium.server.shutdown-timeout-ms", "5000")
      .property("iridium.server.exit-on-fatal-error", "false")
      .start()) {
      final WebServerConfig config = context.get(WebServerConfig.class);
      assertEquals("127.0.0.1", config.host());
      assertEquals(0, config.configuredPort());
      assertEquals(0, config.port());
      assertTrue(config.offloadAll());
      assertEquals(8_192, config.maxHeaderSize());
      assertEquals(50, config.maxHeaders());
      assertEquals(2_097_152L, config.maxBodySize());
      assertEquals(8_388_608L, config.maxBufferedBodyBytes());
      assertEquals(5_000, config.requestParseTimeoutMs());
      assertEquals(15_000, config.readTimeoutMs());
      assertEquals(15_000, config.writeTimeoutMs());
      assertEquals(20_000, config.idleTimeoutMs());
      assertEquals(512, config.maxConnections());
      assertEquals(5_000L, config.shutdownTimeoutMs());
      assertFalse(config.exitOnFatalError());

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
    assertEquals("http://127.0.0.1:8080", WebServerConfig.of("0.0.0.0", 8080, false).baseUrl());
    assertEquals("http://127.0.0.1:8080", WebServerConfig.of("::", 8080, false).baseUrl());
    assertEquals("http://127.0.0.1:8080", WebServerConfig.of("[::]", 8080, false).baseUrl());
    assertEquals("http://127.0.0.1:8080", WebServerConfig.of("   ", 8080, false).baseUrl());
    assertEquals("http://localhost:9090", WebServerConfig.of("localhost", 9090, false).baseUrl());

    final WebServerConfig a = WebServerConfig.of("127.0.0.1", 8080, false);
    final WebServerConfig b = WebServerConfig.of("127.0.0.1", 8080, false);
    final WebServerConfig c = WebServerConfig.of("127.0.0.1", 9090, true);
    assertEquals(a, b);
    assertEquals(a.hashCode(), b.hashCode());
    assertNotEquals(a, c);
    assertEquals(WebServerConfig.defaults(), WebServerConfig.of("0.0.0.0", 8080, false));
    assertTrue(a.toString().contains("8080"));
  }

  @Test
  void rejectsInvalidLimitsAndTimeouts() {
    assertThrows(IllegalArgumentException.class, () -> WebServerConfig.of("0.0.0.0", -1, false));
    assertThrows(IllegalArgumentException.class, () -> WebServerConfig.of("0.0.0.0", 65_536, false));
    assertThrows(IllegalArgumentException.class, () -> new WebServerConfig(
      "0.0.0.0", 8080, false, 0, 100, 1024L, 1024L, 1000, 1000, 1000, 1000, 10, 1000L, true));
    assertThrows(IllegalArgumentException.class, () -> new WebServerConfig(
      "0.0.0.0", 8080, false, 1024, 0, 1024L, 1024L, 1000, 1000, 1000, 1000, 10, 1000L, true));
    assertThrows(IllegalArgumentException.class, () -> new WebServerConfig(
      "0.0.0.0", 8080, false, 1024, 100, 0L, 1024L, 1000, 1000, 1000, 1000, 10, 1000L, true));
    assertThrows(IllegalArgumentException.class, () -> new WebServerConfig(
      "0.0.0.0", 8080, false, 1024, 100, 1024L, 0L, 1000, 1000, 1000, 1000, 10, 1000L, true));
    assertThrows(IllegalArgumentException.class, () -> new WebServerConfig(
      "0.0.0.0", 8080, false, 1024, 100, 1024L, 1024L, -1, 1000, 1000, 1000, 10, 1000L, true));
    assertThrows(IllegalArgumentException.class, () -> new WebServerConfig(
      "0.0.0.0", 8080, false, 1024, 100, 1024L, 1024L, 1000, -1, 1000, 1000, 10, 1000L, true));
    assertThrows(IllegalArgumentException.class, () -> new WebServerConfig(
      "0.0.0.0", 8080, false, 1024, 100, 1024L, 1024L, 1000, 1000, -1, 1000, 10, 1000L, true));
    assertThrows(IllegalArgumentException.class, () -> new WebServerConfig(
      "0.0.0.0", 8080, false, 1024, 100, 1024L, 1024L, 1000, 1000, 1000, -1, 10, 1000L, true));
    assertThrows(IllegalArgumentException.class, () -> new WebServerConfig(
      "0.0.0.0", 8080, false, 1024, 100, 1024L, 1024L, 1000, 1000, 1000, 1000, 0, 1000L, true));
    assertThrows(IllegalArgumentException.class, () -> new WebServerConfig(
      "0.0.0.0", 8080, false, 1024, 100, 1024L, 1024L, 1000, 1000, 1000, 1000, 10, -1L, true));
  }
}
