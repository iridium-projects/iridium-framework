package io.iridium4j.core.util;

import io.iridium4j.core.annotation.Internal;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * General-purpose string helpers.
 */
@Internal
public final class StringUtils {

  private StringUtils() {
  }

  /**
   * Returns the first non-null, non-blank value.
   *
   * @param values the candidate values, may be {@code null}
   * @return the first meaningful value, or {@code null} if none qualifies
   */
  public static String firstNonBlank(final String... values) {
    if (values == null) {
      return null;
    }
    for (final String value : values) {
      if (value != null && !value.isBlank()) {
        return value;
      }
    }
    return null;
  }

  /**
   * Lowercases the first character of the given name.
   *
   * @param name the name, may be {@code null}
   * @return the decapitalized name, or the input when null or empty
   */
  public static String decapitalize(final String name) {
    if (name == null || name.isEmpty()) {
      return name;
    }
    return Character.toLowerCase(name.charAt(0)) + name.substring(1);
  }

  /**
   * Uppercases the first character of the given name.
   *
   * @param name the name, may be {@code null}
   * @return the capitalized name, or the input when null or empty
   */
  public static String capitalize(final String name) {
    if (name == null || name.isEmpty()) {
      return name;
    }
    return Character.toUpperCase(name.charAt(0)) + name.substring(1);
  }

  /**
   * Quotes a value as a Java-style string literal.
   *
   * <p>Escapes backslashes, double quotes, newlines and carriage returns. A
   * {@code null} value is rendered as the literal {@code null}.
   *
   * @param value the value to quote
   * @return the quoted representation
   */
  public static String quote(final String value) {
    if (value == null) {
      return "null";
    }
    return "\"" + value
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", "\\n")
        .replace("\r", "\\r")
        + "\"";
  }

  /**
   * Tests whether a value is null or blank.
   *
   * @param value the value to test
   * @return {@code true} when null or whitespace-only
   */
  public static boolean blank(final String value) {
    return value == null || value.isBlank();
  }

  /**
   * Splits a delimited value into trimmed, non-empty parts.
   *
   * <p>The separator is matched literally (not as a regular expression).
   *
   * @param value the value to split, may be {@code null}
   * @param separator the delimiter character
   * @return an immutable list of non-empty trimmed parts
   */
  public static List<String> split(final String value, final char separator) {
    if (value == null || value.isEmpty()) {
      return List.of();
    }
    final List<String> parts = new ArrayList<>();
    int start = 0;
    while (true) {
      final int index = value.indexOf(separator, start);
      final String slice = index < 0 ? value.substring(start) : value.substring(start, index);
      final String trimmed = slice.trim();
      if (!trimmed.isEmpty()) {
        parts.add(trimmed);
      }
      if (index < 0) {
        break;
      }
      start = index + 1;
    }
    return List.copyOf(parts);
  }

  /**
   * Returns the simple name of a qualified name.
   *
   * @param qualified the qualified name, may be {@code null}
   * @return the part after the last dot, or the input when it contains no dot
   */
  public static String simpleName(final String qualified) {
    if (qualified == null || qualified.isEmpty()) {
      return qualified;
    }

    final int dot = qualified.lastIndexOf('.');

    return dot < 0 ? qualified : qualified.substring(dot + 1);
  }

  /**
   * Returns the package name of a dot-qualified name.
   *
   * @param qualified the qualified name, may be {@code null}
   * @return the part before the last dot, or an empty string when absent, null, or empty
   */
  public static String packageName(final String qualified) {
    if (qualified == null || qualified.isEmpty()) {
      return "";
    }

    final int dot = qualified.lastIndexOf('.');

    return dot < 0 ? "" : qualified.substring(0, dot);
  }

  /**
   * Removes a trailing suffix from a string when present.
   *
   * @param value the value to inspect, may be {@code null}
   * @param suffix the suffix to remove, may be {@code null}
   * @return the value without the suffix, or the input when null, empty suffix, or not matching
   */
  public static String stripSuffix(final String value, final String suffix) {
    if (value == null || suffix == null || suffix.isEmpty() || !value.endsWith(suffix)) {
      return value;
    }
    return value.substring(0, value.length() - suffix.length());
  }

  /**
   * Removes a leading prefix from a string when present.
   *
   * @param value the value to inspect, may be {@code null}
   * @param prefix the prefix to remove, may be {@code null}
   * @return the value without the prefix, or the input when null, empty prefix, or not matching
   */
  public static String stripPrefix(final String value, final String prefix) {
    if (value == null || prefix == null || prefix.isEmpty() || !value.startsWith(prefix)) {
      return value;
    }
    return value.substring(prefix.length());
  }

  /**
   * Converts ASCII lowercase characters to uppercase using {@link Locale#ROOT}.
   *
   * <p>Returns the input unchanged without allocating when no ASCII lowercase
   * character is present.
   *
   * @param value the value to normalize, may be {@code null}
   * @return the uppercased value, or an empty string when {@code null}
   */
  public static String toUpperAscii(final String value) {
    if (value == null) {
      return "";
    }
    for (int i = 0; i < value.length(); i++) {
      final char c = value.charAt(i);
      if (c >= 'a' && c <= 'z') {
        return value.toUpperCase(Locale.ROOT);
      }
    }
    return value;
  }

  /**
   * Interprets a value as a boolean.
   *
   * <p>Recognizes {@code true/yes/on/1} and {@code false/no/off/0},
   * case-insensitively and ignoring surrounding whitespace.
   *
   * @param raw the value to interpret, may be {@code null}
   * @return the boolean value, or {@code null} when unrecognized or null
   */
  public static Boolean truthy(final String raw) {
    if (raw == null) {
      return null;
    }

    return switch (raw.trim().toLowerCase(Locale.ROOT)) {
      case "true", "yes", "on", "1" -> true;
      case "false", "no", "off", "0" -> false;
      default -> null;
    };
  }

  /**
   * Decodes bytes as a UTF-8 string.
   *
   * @param bytes the bytes to decode, may be {@code null}
   * @return the decoded string, or {@code null} when null or empty
   */
  public static String utf8(final byte[] bytes) {
    return bytes == null || bytes.length == 0 ? null : new String(bytes, StandardCharsets.UTF_8);
  }

  /**
   * Encodes a string as UTF-8 bytes.
   *
   * @param value the string to encode, may be {@code null}
   * @return the encoded bytes, or an empty array when the input is {@code null}
   */
  public static byte[] utf8(final String value) {
    return value == null ? new byte[0] : value.getBytes(StandardCharsets.UTF_8);
  }

  /**
   * Removes the given character from both ends of a value.
   *
   * @param value the value to trim, may be {@code null}
   * @param edge the character to remove
   * @return the trimmed value, or an empty string when the input is {@code null}
   */
  public static String trim(final String value, final char edge) {
    if (value == null) {
      return "";
    }

    int start = 0;
    int end = value.length();

    while (start < end && value.charAt(start) == edge) {
      start++;
    }

    while (end > start && value.charAt(end - 1) == edge) {
      end--;
    }

    return value.substring(start, end);
  }

  /**
   * Removes a single trailing slash ({@code '/'}) from a URL or path when
   * present.
   *
   * @param url the URL or path to normalize
   * @return the value without a trailing slash, or the input when none is present
   */
  public static String stripTrailingSlash(final String url) {
    return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
  }
}
