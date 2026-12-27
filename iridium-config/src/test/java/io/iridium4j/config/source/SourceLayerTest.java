package io.iridium4j.config.source;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class SourceLayerTest {

  @Test
  void ofSkipsNullsAndMatchesRelaxedKeys() {
    final Map<String, String> values = new LinkedHashMap<>();
    values.put("server.port", "8080");
    values.put("server-host", "localhost");
    values.put(null, "ignored");
    values.put("blank", null);

    final SourceLayer layer = SourceLayer.of(values);
    assertEquals("8080", layer.get("server.port"));
    assertEquals("8080", layer.get("Server.Port"));
    assertNull(layer.get("server_port"));
    assertNull(layer.get("missing"));
    assertTrue(layer.contains("Server.Port"));
    assertFalse(layer.contains("ServerPort"));
    assertFalse(layer.contains("blank"));
    assertFalse(layer.contains("missing"));
    assertEquals(Set.of("server.port", "server-host"), layer.keys());
  }

  @Test
  void ofTreatsNullMapAsEmpty() {
    final SourceLayer layer = SourceLayer.of(null);
    assertNull(layer.get("anything"));
    assertFalse(layer.contains("anything"));
    assertTrue(layer.keys().isEmpty());
  }

  @Test
  void putIgnoresNullKeyOrValue() {
    final SourceLayer layer = new SourceLayer();
    layer.put(null, "value");
    layer.put("key", null);
    layer.put("key", "value");
    assertEquals("value", layer.get("key"));
    assertTrue(layer.contains("KEY"));
  }

  @Test
  void tracksEmptyIndexedAndListDefinitions() {
    final SourceLayer empty = new SourceLayer();
    assertTrue(empty.isEmpty());
    assertFalse(empty.hasIndex("items", 0));
    assertFalse(empty.hasAnyIndex("items"));
    assertFalse(empty.definesList("items"));

    final SourceLayer indexed = SourceLayer.of(Map.of(
      "security.api-keys[0]", "dev-key",
      "endpoints[1].host", "ci.local",
      "matrix[0][1]", "42",
      "bad[abc]", "ignored",
      "items2[0]", "sibling",
      "items.sub[0]", "nested"
    ));
    assertFalse(indexed.isEmpty());
    assertTrue(indexed.hasIndex("security.api-keys", 0));
    assertTrue(indexed.hasIndex("security.apiKeys", 0));
    assertFalse(indexed.hasIndex("security.api-keys", 1));
    assertFalse(indexed.hasIndex("security.api-keys", -1));
    assertTrue(indexed.hasAnyIndex("security.apiKeys"));
    assertTrue(indexed.definesList("security.api-keys"));

    assertFalse(indexed.hasIndex("endpoints", 0));
    assertTrue(indexed.hasIndex("endpoints", 1));
    assertTrue(indexed.hasAnyIndex("endpoints"));
    assertTrue(indexed.definesList("endpoints"));

    assertTrue(indexed.hasIndex("matrix", 0));
    assertTrue(indexed.hasAnyIndex("matrix"));

    assertFalse(indexed.hasAnyIndex("bad"));
    assertFalse(indexed.hasAnyIndex("items"));
    assertFalse(indexed.definesList("items"));

    final SourceLayer emptyListScalar = SourceLayer.of(Map.of("security.api-keys", ""));
    assertFalse(emptyListScalar.hasIndex("security.api-keys", 0));
    assertFalse(emptyListScalar.hasAnyIndex("security.api-keys"));
    assertTrue(emptyListScalar.definesList("security.api-keys"));
  }
}
