package cc.asylum.iridium.core.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ConfigLookupTest {

  @Test
  void returnsFallbacksWhenNoProviderIsRegistered() {
    assertEquals("0.0.0.0", ConfigLookup.readString("iridium.server.host", "0.0.0.0"));
    assertEquals(8080, ConfigLookup.readInt("iridium.server.port", 8080));
    assertTrue(ConfigLookup.readBool("iridium.feature.enabled", true));
    assertFalse(ConfigLookup.readBool("iridium.feature.disabled", false));
  }
}
