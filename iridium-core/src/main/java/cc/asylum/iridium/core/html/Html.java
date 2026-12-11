package cc.asylum.iridium.core.html;

import cc.asylum.iridium.core.annotation.Internal;

/**
 * Utility methods for producing HTML-safe text.
 */
@Internal
public final class Html {

  private Html() {
  }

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
