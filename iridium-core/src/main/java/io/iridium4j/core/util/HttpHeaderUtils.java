package io.iridium4j.core.util;

import io.iridium4j.core.annotation.Internal;

/**
 * Validation helpers for HTTP header names and values per RFC 9110 to prevent
 * CRLF and header injection attacks.
 */
@Internal
public final class HttpHeaderUtils {

  private static final boolean[] TCHAR = new boolean[128];

  static {
    for (char c = 'A'; c <= 'Z'; c++) {
      TCHAR[c] = true;
    }
    for (char c = 'a'; c <= 'z'; c++) {
      TCHAR[c] = true;
    }
    for (char c = '0'; c <= '9'; c++) {
      TCHAR[c] = true;
    }
    final String symbols = "!#$%&'*+-.^_`|~";
    for (int i = 0; i < symbols.length(); i++) {
      TCHAR[symbols.charAt(i)] = true;
    }
  }

  private HttpHeaderUtils() {
  }

  /**
   * Validates that {@code name} is a non-null, non-empty RFC 9110 token
   * ({@code 1*tchar}).
   *
   * @param name the header name to validate
   * @return the validated header name
   * @throws IllegalArgumentException if {@code name} is null, empty, or contains invalid characters
   */
  public static String validateHeaderName(final String name) {
    if (name == null || name.isEmpty()) {
      throw new IllegalArgumentException("HTTP header name must not be null or empty");
    }

    for (int i = 0; i < name.length(); i++) {
      final char ch = name.charAt(i);
      if (ch >= TCHAR.length || !TCHAR[ch]) {
        throw new IllegalArgumentException(
          "Invalid HTTP header name: illegal character 0x" + Integer.toHexString(ch) + " at index " + i
        );
      }
    }

    return name;
  }

  /**
   * Validates that {@code value} is non-null and contains only permitted HTTP
   * header field-value characters (HTAB {@code 0x09}, SP {@code 0x20}, VCHAR
   * {@code 0x21..0x7E}, and obs-text {@code 0x80..0xFF}; no CR, LF, NUL, other
   * control characters, DEL {@code 0x7F}, or characters above {@code 0xFF}).
   *
   * @param value the header value to validate
   * @return the validated header value
   * @throws IllegalArgumentException if {@code value} is null or contains prohibited characters
   */
  public static String validateHeaderValue(final String value) {
    if (value == null) {
      throw new IllegalArgumentException("HTTP header value must not be null");
    }

    for (int i = 0; i < value.length(); i++) {
      final char ch = value.charAt(i);
      if ((ch < 0x20 && ch != '\t') || ch == 0x7F || ch > 0xFF) {
        throw new IllegalArgumentException(
          "Invalid HTTP header value: illegal character 0x" + Integer.toHexString(ch) + " at index " + i
        );
      }
    }

    return value;
  }
}
