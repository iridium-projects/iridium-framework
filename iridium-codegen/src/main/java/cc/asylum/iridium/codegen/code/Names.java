package cc.asylum.iridium.codegen.code;

import java.util.HashMap;
import java.util.Map;

/**
 * Generates unique names by appending a per-prefix sequence number.
 *
 * <p>Instances keep mutable per-prefix counters and are not thread-safe.
 */
public final class Names {

  private final Map<String, Integer> counts = new HashMap<>();

  /**
   * Returns the next unique name for the given prefix.
   *
   * @param prefix the name prefix
   * @return the prefix followed by an incrementing index
   */
  public String next(final String prefix) {
    final int index = counts.getOrDefault(prefix, 0);
    counts.put(prefix, index + 1);
    return prefix + index;
  }
}
