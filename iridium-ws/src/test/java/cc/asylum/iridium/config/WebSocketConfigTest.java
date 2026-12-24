package cc.asylum.iridium.config;

import cc.asylum.iridium.core.bean.BeanPool;
import cc.asylum.iridium.ws.client.WebSocketEndpointResolver;
import cc.asylum.iridium.ws.server.WebSocketServerLifecycle;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class WebSocketConfigTest {

  @Test
  void defaultsMatchExpectedValues() {
    final WebSocketConfig defaults = WebSocketConfig.defaults();
    assertEquals("0.0.0.0", defaults.host());
    assertEquals(8081, defaults.port());
    assertEquals(65_536, defaults.maxFrameSize());
    assertNull(defaults.clientUrl());
  }

  @Test
  void clampsMaxFrameSizeToMinimum() {
    assertEquals(1024, new WebSocketConfig("0.0.0.0", 8081, 256, null).maxFrameSize());
    assertEquals(1024, new WebSocketConfig("0.0.0.0", 8081, 0, null).maxFrameSize());
    assertEquals(1024, new WebSocketConfig("0.0.0.0", 8081, -1, null).maxFrameSize());
    assertEquals(65_536, new WebSocketConfig("0.0.0.0", 8081, 65_536, null).maxFrameSize());
    assertEquals(131_072, new WebSocketConfig("0.0.0.0", 8081, 131_072, null).maxFrameSize());
  }

  @Test
  void registersWebSocketConfigAndDependentComponentsInBeanPool() {
    BeanPool.initialize();
    try {
      final Optional<WebSocketConfig> found = BeanPool.instance().find(WebSocketConfig.class);
      assertTrue(found.isPresent());
      final WebSocketConfig config = found.orElseThrow();
      assertEquals("0.0.0.0", config.host());
      assertEquals(8081, config.port());
      assertEquals(65_536, config.maxFrameSize());
      assertNull(config.clientUrl());

      assertTrue(BeanPool.instance().find(WebSocketEndpointResolver.class).isPresent());
      assertTrue(BeanPool.instance().find(WebSocketServerLifecycle.class).isPresent());
    } finally {
      BeanPool.instance().clear();
    }
  }
}
