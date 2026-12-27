package io.iridium4j.web.view;

import io.iridium4j.core.annotation.Internal;
import io.iridium4j.core.util.StringUtils;

import java.util.Optional;

/**
 * Helpers for normalizing view names and mapping between view names and
 * classpath resource paths.
 */
@Internal
final class ViewPaths {

  static final String INDEX_FILE = "index.html";
  private static final String INDEX_SUFFIX = "/" + INDEX_FILE;

  private ViewPaths() {
  }

  /**
   * Validates and normalizes a raw view name by trimming outer slashes and
   * rejecting blank values, backslashes, empty segments, and dot segments.
   *
   * @param raw the raw view name to normalize
   * @return the normalized view name
   * @throws IllegalArgumentException if {@code raw} is not a valid view name
   */
  static String normalize(final String raw) {
    if (StringUtils.blank(raw) || raw.contains("\\")) {
      throw new IllegalArgumentException("Invalid view name: " + raw);
    }

    final String stripped = StringUtils.trim(raw.trim(), '/');
    if (stripped.isEmpty()) {
      throw new IllegalArgumentException("Invalid view name: " + raw);
    }

    for (final String segment : stripped.split("/", -1)) {
      if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment)) {
        throw new IllegalArgumentException("Invalid view name: " + raw);
      }
    }

    return stripped;
  }

  /**
   * Builds the classpath resource path for a view's {@code index.html} file.
   *
   * @param root the normalized views root folder
   * @param name the normalized view name
   * @return the classpath resource path to the view's {@code index.html}
   */
  static String resourcePath(final String root, final String name) {
    return root + "/" + name + INDEX_SUFFIX;
  }

  /**
   * Extracts a view name from a classpath resource path under {@code root}.
   *
   * @param root         the views root folder
   * @param resourcePath the classpath resource path
   * @return the extracted view name, or empty if the path does not match a view
   */
  static Optional<String> extractName(final String root, final String resourcePath) {
    final String prefix = root + "/";
    if (!resourcePath.startsWith(prefix) || !resourcePath.endsWith(INDEX_SUFFIX)) {
      return Optional.empty();
    }

    final int nameStart = prefix.length();
    final int nameEnd = resourcePath.length() - INDEX_SUFFIX.length();
    if (nameEnd <= nameStart) {
      return Optional.empty();
    }

    return Optional.of(resourcePath.substring(nameStart, nameEnd));
  }
}
