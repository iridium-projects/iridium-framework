package cc.asylum.iridium.config;

import cc.asylum.iridium.core.config.ConfigLookup;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class IridiumConfigLookupTest {

  @Test
  void readsDefaultsAndConfiguredSystemPropertiesViaServiceLoader() {
    final String hostKey = "iridium.test.lookup.host";
    final String portKey = "iridium.test.lookup.port";
    final String flagKey = "iridium.test.lookup.flag";

    System.setProperty(hostKey, "127.0.0.1");
    System.setProperty(portKey, "9090");
    System.setProperty(flagKey, "true");
    try {
      assertEquals("127.0.0.1", ConfigLookup.readString(hostKey, "0.0.0.0"));
      assertEquals(9090, ConfigLookup.readInt(portKey, 8080));
      assertTrue(ConfigLookup.readBool(flagKey, false));

      assertEquals("0.0.0.0", ConfigLookup.readString("iridium.test.lookup.missing.host", "0.0.0.0"));
      assertEquals(8080, ConfigLookup.readInt("iridium.test.lookup.missing.port", 8080));
      assertFalse(ConfigLookup.readBool("iridium.test.lookup.missing.flag", false));
    } finally {
      System.clearProperty(hostKey);
      System.clearProperty(portKey);
      System.clearProperty(flagKey);
    }
  }
}
