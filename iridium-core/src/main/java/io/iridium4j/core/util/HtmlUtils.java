package io.iridium4j.core.util;

import io.iridium4j.core.annotation.Internal;

/**
 * HTML escaping utilities.
 */
@Internal
public final class HtmlUtils {

  private HtmlUtils() {}

  /**
   * Escapes the characters that are significant in HTML text and attributes.
   *
   * <p>Escapes {@code &}, {@code <}, {@code >}, {@code "} and {@code '}.
   *
   * @param value the text to escape, may be {@code null}
   * @return the escaped text, or {@code null} when the input is {@code null}
   */
  public static String escape(final String value) {
    if (value == null) {
      return null;
    }

    return value
      .replace("&", "&amp;")
      .replace("<", "&lt;")
      .replace(">", "&gt;")
      .replace("\"", "&quot;")
      .replace("'", "&#39;");
  }
}
