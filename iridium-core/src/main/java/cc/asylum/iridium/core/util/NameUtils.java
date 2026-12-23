package cc.asylum.iridium.core.util;

import cc.asylum.iridium.core.annotation.Internal;

/**
 * Helpers for converting resource and class names.
 */
@Internal
public final class NameUtils {

  private NameUtils() {
  }

  /**
   * Converts a relative resource path into a binary class name.
   *
   * <p>A trailing {@code .class} extension is removed and both {@code /} and
   * {@code \} separators are replaced with {@code .}.
   *
   * @param relative the relative resource name, may be {@code null}
   * @return the binary name, or {@code null} when the input is {@code null}
   */
  public static String binary(final String relative) {
    if (relative == null) {
      return null;
    }
    return StringUtils.stripSuffix(relative, ".class").replace('/', '.').replace('\\', '.');
  }
}
