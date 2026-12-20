package cc.asylum.iridium.core.util;

import cc.asylum.iridium.core.annotation.Internal;

/**
 * Helpers for normalizing and inspecting URL-style paths.
 */
@Internal
public final class Paths {

  private Paths() {
  }

  /**
   * Joins two path segments with a single separating slash.
   *
   * <p>Leading and trailing slashes on both inputs are collapsed so the result
   * always starts with {@code /} and never contains a doubled separator.
   *
   * @param prefix the leading path segment
   * @param path the trailing path segment
   * @return the joined path
   */
  public static String join(final String prefix, final String path) {
    final String head = Strings.trim(prefix, '/');
    final String tail = Strings.trim(path, '/');
    if (head.isEmpty()) {
      return tail.isEmpty() ? "/" : "/" + tail;
    }
    return tail.isEmpty() ? "/" + head : "/" + head + "/" + tail;
  }

  /**
   * Splits a path into its segments.
   *
   * <p>Trailing empty segments are preserved. A null, empty or root path yields
   * a single empty segment.
   *
   * @param path the path to split
   * @return the path segments
   */
  public static String[] segments(final String path) {
    if (path == null || path.isEmpty() || "/".equals(path)) {
      return new String[] {""};
    }
    final String normalized = normalize(path);
    int count = 1;
    for (int i = 0; i < normalized.length(); i++) {
      if (normalized.charAt(i) == '/') {
        count++;
      }
    }
    final String[] parts = new String[count];
    int part = 0;
    int start = 0;
    for (int i = 0; i < normalized.length(); i++) {
      if (normalized.charAt(i) == '/') {
        parts[part++] = normalized.substring(start, i);
        start = i + 1;
      }
    }
    parts[part] = normalized.substring(start);
    return parts;
  }

  /**
   * Extracts the name from a {@code {name}} path segment.
   *
   * @param segment the segment to inspect, may be {@code null}
   * @return the variable name, or {@code null} when the segment is not a variable
   */
  public static String variable(final String segment) {
    if (segment == null || segment.length() < 2
        || segment.charAt(0) != '{'
        || segment.charAt(segment.length() - 1) != '}') {
      return null;
    }
    return segment.substring(1, segment.length() - 1);
  }

  /**
   * Normalizes a path to start with {@code /} and have no trailing slash.
   *
   * <p>A null or empty path becomes {@code "/"}.
   *
   * @param path the path to normalize
   * @return the normalized path
   */
  public static String normalize(final String path) {
    if (path == null || path.isEmpty()) {
      return "/";
    }
    String normalized = path.charAt(0) == '/' ? path : "/" + path;
    if (normalized.length() > 1 && normalized.charAt(normalized.length() - 1) == '/') {
      normalized = normalized.substring(0, normalized.length() - 1);
    }
    return normalized;
  }
}
