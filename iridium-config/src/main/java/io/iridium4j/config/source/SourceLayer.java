package io.iridium4j.config.source;

import io.iridium4j.config.ConfigError;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * A single layer of configuration values that resolves keys both exactly and
 * with a relaxed canonical form.
 */
public final class SourceLayer {

  private final Map<String, String> exact = new LinkedHashMap<>();
  private final Map<String, String> relaxed = new LinkedHashMap<>();

  /**
   * Creates a layer populated with all non-null entries from {@code values}.
   *
   * @param values the initial key/value pairs, may be {@code null}
   * @return a new populated source layer
   */
  static SourceLayer of(final Map<String, String> values) {
    final SourceLayer layer = new SourceLayer();
    if (values != null) {
      values.forEach(layer::put);
    }
    return layer;
  }

  /**
   * Stores a key/value pair under both its exact key and its canonical key,
   * ignoring {@code null} keys or values.
   *
   * @param key   the configuration key
   * @param value the configuration value
   */
  void put(final String key, final String value) {
    if (key == null || value == null) {
      return;
    }
    exact.put(key, value);
    relaxed.put(Keys.canonical(key), value);
  }

  /**
   * Looks up a value by exact key, falling back to its canonical form.
   *
   * @param key the configuration key
   * @return the stored value, or {@code null} when absent
   */
  String get(final String key) {
    if (exact.containsKey(key)) {
      return exact.get(key);
    }
    return relaxed.get(Keys.canonical(key));
  }

  /**
   * Reports whether the key is present in exact or canonical form.
   *
   * @param key the configuration key
   * @return {@code true} when the key exists in this layer
   */
  boolean contains(final String key) {
    return exact.containsKey(key) || relaxed.containsKey(Keys.canonical(key));
  }

  /**
   * Returns all exact keys stored in this layer.
   *
   * @return the set of exact keys
   */
  Set<String> keys() {
    return exact.keySet();
  }
}
