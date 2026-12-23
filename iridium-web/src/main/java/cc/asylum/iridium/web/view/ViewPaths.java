package cc.asylum.iridium.web.view;

import cc.asylum.iridium.core.annotation.Internal;
import cc.asylum.iridium.core.util.StringUtils;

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

  static String resourcePath(final String root, final String name) {
    return root + "/" + name + INDEX_SUFFIX;
  }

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
