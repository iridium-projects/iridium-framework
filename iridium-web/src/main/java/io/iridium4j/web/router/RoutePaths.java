package io.iridium4j.web.router;

import io.iridium4j.core.annotation.Internal;
import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.config.ConfigLookup;
import io.iridium4j.core.util.PathUtils;

/**
 * Runtime helper for resolving and validating dynamic HTTP route paths that
 * contain {@code ${property:default}} placeholders.
 */
@Internal
public final class RoutePaths {

  private RoutePaths() {
  }

  /**
   * Resolves configuration placeholders in {@code rawPath}, normalizes the
   * resulting path, and validates that it contains no unsafe or malformed
   * characters or traversal segments.
   *
   * @param pool    the active bean pool used for configuration lookup
   * @param rawPath the raw route path template
   * @return the normalized, validated route path
   * @throws IllegalArgumentException if the resolved path is unsafe or invalid
   */
  public static String resolve(final BeanPool pool, final String rawPath) {
    if (rawPath == null || rawPath.isEmpty()) {
      return "/";
    }

    final String expanded = ConfigLookup.resolvePlaceholders(pool, rawPath);
    final String normalized = PathUtils.normalize(expanded);
    validateNormalized(normalized);
    return normalized;
  }

  /**
   * Resolves and validates a controller prefix and method path separately,
   * joining them with {@link PathUtils#join(String, String)}.
   *
   * @param pool   the active bean pool used for configuration lookup
   * @param prefix the controller route prefix (may be empty or contain placeholders)
   * @param path   the method route path (may be empty or contain placeholders)
   * @return the normalized, validated full route path
   * @throws IllegalArgumentException if either resolved segment is unsafe or invalid
   */
  public static String resolve(final BeanPool pool, final String prefix, final String path) {
    final String resolvedPrefix = prefix == null || prefix.isEmpty() ? "" : resolve(pool, prefix);
    final String resolvedPath = path == null || path.isEmpty() ? "" : resolve(pool, path);
    return PathUtils.join(resolvedPrefix, resolvedPath);
  }

  private static void validateNormalized(final String value) {
    for (int i = 0; i < value.length(); i++) {
      final char ch = value.charAt(i);
      if (ch < 0x20 || ch == 0x7F || Character.isWhitespace(ch)
        || ch == '\'' || ch == '"' || ch == '`' || ch == '\\'
        || ch == '<' || ch == '>' || ch == '?' || ch == '#') {
        throw new IllegalArgumentException("Unsafe character in route path: '" + value + "'");
      }
    }

    if (PathUtils.decodePath(value).isErr()) {
      throw new IllegalArgumentException("Invalid route path: '" + value + "'");
    }
  }
}
