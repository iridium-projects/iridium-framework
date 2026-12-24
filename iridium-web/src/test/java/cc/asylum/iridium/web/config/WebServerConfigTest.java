package cc.asylum.iridium.web.config;

import cc.asylum.iridium.core.bean.BeanPool;
import cc.asylum.iridium.web.webserver.WebServerLifecycle;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class WebServerConfigTest {

  @Test
  void defaultsMatchExpectedValues() {
    final WebServerConfig defaults = WebServerConfig.defaults();
    assertEquals("0.0.0.0", defaults.host());
    assertEquals(8080, defaults.port());
    assertFalse(defaults.offloadAll());
  }

  @Test
  void registersWebServerConfigAndLifecycleInBeanPool() {
    BeanPool.initialize();
    try {
      final Optional<WebServerConfig> found = BeanPool.instance().find(WebServerConfig.class);
      assertTrue(found.isPresent());
      final WebServerConfig config = found.orElseThrow();
      assertEquals("0.0.0.0", config.host());
      assertEquals(8080, config.port());
      assertFalse(config.offloadAll());

      assertTrue(BeanPool.instance().find(WebServerLifecycle.class).isPresent());
    } finally {
      BeanPool.instance().clear();
    }
  }
}
