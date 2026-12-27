package io.iridium4j.config.source;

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
    this.exact.put(key, value);
    this.relaxed.put(Keys.canonical(key), value);
  }

  /**
   * Looks up a value by exact key, falling back to its canonical form.
   *
   * @param key the configuration key
   * @return the stored value, or {@code null} when absent
   */
  String get(final String key) {
    if (this.exact.containsKey(key)) {
      return this.exact.get(key);
    }
    return this.relaxed.get(Keys.canonical(key));
  }

  /**
   * Reports whether the key is present in exact or canonical form.
   *
   * @param key the configuration key
   * @return {@code true} when the key exists in this layer
   */
  boolean contains(final String key) {
    return this.exact.containsKey(key) || this.relaxed.containsKey(Keys.canonical(key));
  }

  /**
   * Reports whether this layer contains no entries.
   *
   * @return {@code true} when empty
   */
  boolean isEmpty() {
    return this.exact.isEmpty();
  }

  /**
   * Reports whether this layer defines an indexed entry at {@code index} under
   * {@code prefix} (either directly or as a nested field/index).
   *
   * @param prefix the list key prefix
   * @param index  the zero-based element index
   * @return {@code true} when the indexed entry exists in this layer
   */
  boolean hasIndex(final String prefix, final int index) {
    if (index < 0 || this.exact.isEmpty()) {
      return false;
    }

    final String token = prefix + "[" + index + "]";
    if (this.exact.containsKey(token)) {
      return true;
    }

    final String canonical = Keys.canonical(token);
    if (this.relaxed.containsKey(canonical)) {
      return true;
    }

    final String canonicalDot = canonical + ".";
    final String canonicalBracket = canonical + "[";
    for (final String key : this.relaxed.keySet()) {
      if (key.startsWith(canonicalDot) || key.startsWith(canonicalBracket)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Reports whether this layer defines any indexed entry under {@code prefix}.
   *
   * @param prefix the list key prefix
   * @return {@code true} when any numeric index entry exists under {@code prefix}
   */
  boolean hasAnyIndex(final String prefix) {
    if (this.relaxed.isEmpty()) {
      return false;
    }

    final String bracketPrefix = Keys.canonical(prefix) + "[";
    for (final String key : this.relaxed.keySet()) {
      if (this.isIndexedUnder(key, bracketPrefix)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Reports whether this layer defines a list for {@code prefix}, either via a
   * scalar/empty value or via indexed entries.
   *
   * @param prefix the list key prefix
   * @return {@code true} when this layer owns the list definition
   */
  boolean definesList(final String prefix) {
    return this.contains(prefix) || this.hasAnyIndex(prefix);
  }

  /**
   * Returns all exact keys stored in this layer.
   *
   * @return the set of exact keys
   */
  Set<String> keys() {
    return this.exact.keySet();
  }

  private boolean isIndexedUnder(final String canonicalKey, final String bracketPrefix) {
    if (!canonicalKey.startsWith(bracketPrefix)) {
      return false;
    }

    final int start = bracketPrefix.length();
    final int close = canonicalKey.indexOf(']', start);
    if (close <= start) {
      return false;
    }

    for (int i = start; i < close; i++) {
      final char ch = canonicalKey.charAt(i);
      if (ch < '0' || ch > '9') {
        return false;
      }
    }

    final int next = close + 1;
    if (next == canonicalKey.length()) {
      return true;
    }
    final char after = canonicalKey.charAt(next);
    return after == '.' || after == '[';
  }
}
