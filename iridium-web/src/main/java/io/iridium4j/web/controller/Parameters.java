package io.iridium4j.web.controller;

import io.iridium4j.core.annotation.Internal;
import io.iridium4j.core.util.NumberUtils;
import io.iridium4j.core.util.StringUtils;
import io.iridium4j.web.router.Request;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Helper methods used by generated handler code to read and parse request
 * parameters.
 */
@Internal
public final class Parameters {

  private static final String APPLICATION_PREFIX = "application/";
  private static final String PLUS_JSON_SUFFIX = "+json";
  private static final int MIN_STRUCTURED_JSON_LENGTH = APPLICATION_PREFIX.length() + PLUS_JSON_SUFFIX.length();

  private Parameters() {
  }

  /**
   * Reads a path variable, falling back to a default when absent.
   *
   * @param request      the current request
   * @param name         the variable name
   * @param defaultValue value returned when the variable is missing
   * @return the variable value or the default
   */
  public static String pathVariable(
    final Request request,
    final String name,
    final String defaultValue
  ) {
    final String value = request.pathVariable(name);
    return value == null ? defaultValue : value;
  }

  /**
   * Reads the first value of a query parameter, falling back to a default.
   *
   * @param request      the current request
   * @param name         the parameter name
   * @param defaultValue value returned when the parameter is missing
   * @return the parameter value or the default
   */
  public static String query(
    final Request request,
    final String name,
    final String defaultValue
  ) {
    final String value = request.query(name);
    return value == null ? defaultValue : value;
  }

  /**
   * Reads all values of a query parameter.
   *
   * @param request the current request
   * @param name    the parameter name
   * @return the values, or an empty list when absent
   */
  public static List<String> queries(final Request request, final String name) {
    if (request.queryParameters() == null) {
      return List.of();
    }

    final var values = request.queryParameters().get(name);
    if (values == null) {
      return List.of();
    }

    return values instanceof final List<String> list ? list : List.copyOf(values);
  }

  /**
   * Reads the first value of a header, falling back to a default.
   *
   * @param request      the current request
   * @param name         the header name
   * @param defaultValue value returned when the header is missing
   * @return the header value or the default
   */
  public static String header(
    final Request request,
    final String name,
    final String defaultValue
  ) {
    final String value = request.header(name);
    return value == null ? defaultValue : value;
  }

  /**
   * Reads all values of a header.
   *
   * @param request the current request
   * @param name    the header name
   * @return the values, or an empty list when absent
   */
  public static List<String> headers(final Request request, final String name) {
    return request.headers(name);
  }

  /**
   * Reads a cookie value from the {@code Cookie} header, falling back to a
   * default when absent.
   *
   * @param request      the current request
   * @param name         the cookie name
   * @param defaultValue value returned when the cookie is missing
   * @return the cookie value or the default
   */
  public static String cookie(
    final Request request,
    final String name,
    final String defaultValue
  ) {
    for (final String cookieHeader : request.headers("Cookie")) {
      int start = 0;
      final int length = cookieHeader.length();

      while (start < length) {
        int end = cookieHeader.indexOf(';', start);
        if (end < 0) {
          end = length;
        }

        int left = start;
        int right = end;
        while (left < right && cookieHeader.charAt(left) <= ' ') {
          left++;
        }

        while (right > left && cookieHeader.charAt(right - 1) <= ' ') {
          right--;
        }

        final int index = cookieHeader.indexOf('=', left);
        if (index > left && index < right && index - left == name.length()
          && cookieHeader.regionMatches(left, name, 0, name.length())) {
          return cookieHeader.substring(index + 1, right);
        }

        start = end + 1;
      }
    }

    return defaultValue;
  }

  /**
   * Reads the request body as UTF-8 text.
   *
   * @param request the current request
   * @return the body text, or {@code null} when there is no body
   */
  public static String body(final Request request) {
    return text(request.body());
  }

  /**
   * Decodes bytes as UTF-8 text.
   *
   * @param bytes the bytes to decode
   * @return the decoded text, or {@code null} when {@code bytes} is null
   */
  public static String text(final byte[] bytes) {
    return StringUtils.utf8(bytes);
  }

  /**
   * Returns the request body bytes.
   *
   * @param request the current request
   * @return the body bytes, or {@code null} when the body is absent or empty
   */
  public static byte[] bodyBytes(final Request request) {
    final byte[] bytes = request.body();
    return bytes == null || bytes.length == 0 ? null : bytes;
  }

  /**
   * Checks whether the request carries a JSON {@code Content-Type} header
   * ({@code application/json} or structured {@code application/*+json},
   * ignoring parameters such as {@code ; charset=utf-8}).
   *
   * @param request the current request
   * @return {@code true} if the content type is JSON
   */
  public static boolean isJsonContentType(final Request request) {
    if (request == null) {
      return false;
    }

    final String header = request.header("Content-Type");
    if (StringUtils.blank(header)) {
      return false;
    }

    final int semi = header.indexOf(';');
    final String mediaType = (semi >= 0 ? header.substring(0, semi) : header)
      .trim()
      .toLowerCase(Locale.ROOT);
    if ("application/json".equals(mediaType)) {
      return true;
    }

    return mediaType.startsWith(APPLICATION_PREFIX)
      && mediaType.endsWith(PLUS_JSON_SUFFIX)
      && mediaType.length() > MIN_STRUCTURED_JSON_LENGTH
      && mediaType.indexOf('/', APPLICATION_PREFIX.length()) < 0;
  }

  /**
   * Strictly parses a boolean parameter using {@link StringUtils#truthy(String)}.
   *
   * @param raw the raw parameter text
   * @return the parsed boolean value
   * @throws IllegalArgumentException if {@code raw} is null or not a recognized boolean literal
   */
  public static boolean parseBoolean(final String raw) {
    final Boolean value = StringUtils.truthy(raw);
    if (value == null) {
      throw new IllegalArgumentException("Invalid boolean value");
    }
    return value;
  }

  /**
   * Strictly parses a canonical 36-character RFC 4122 {@link UUID}.
   *
   * @param raw the raw UUID text
   * @return the parsed {@link UUID}
   * @throws IllegalArgumentException if {@code raw} is null or not a valid canonical UUID
   */
  public static UUID parseUuid(final String raw) {
    if (raw == null
      || raw.length() != 36
      || raw.charAt(8) != '-'
      || raw.charAt(13) != '-'
      || raw.charAt(18) != '-'
      || raw.charAt(23) != '-') {
      throw new IllegalArgumentException("Invalid UUID value");
    }

    for (int i = 0; i < 36; i++) {
      if (i == 8 || i == 13 || i == 18 || i == 23) {
        continue;
      }
      final char ch = raw.charAt(i);
      final boolean hex = (ch >= '0' && ch <= '9')
        || (ch >= 'a' && ch <= 'f')
        || (ch >= 'A' && ch <= 'F');
      if (!hex) {
        throw new IllegalArgumentException("Invalid UUID value");
      }
    }

    return UUID.fromString(raw);
  }

  /**
   * Strictly parses a single-character parameter.
   *
   * @param raw the raw character text
   * @return the single character
   * @throws IllegalArgumentException if {@code raw} is null or does not have length {@code 1}
   */
  public static char parseChar(final String raw) {
    if (raw == null || raw.length() != 1) {
      throw new IllegalArgumentException("Invalid character value");
    }
    return raw.charAt(0);
  }

  /**
   * Parses a bounded {@link BigDecimal} via {@link NumberUtils#parseBigDecimal(String)}.
   *
   * @param raw the raw decimal text
   * @return the parsed {@link BigDecimal}
   * @throws NumberFormatException if {@code raw} is malformed or exceeds scale/length bounds
   */
  public static BigDecimal parseBigDecimal(final String raw) {
    return NumberUtils.parseBigDecimal(raw);
  }

  /**
   * Parses a bounded {@link BigInteger} via {@link NumberUtils#parseBigInteger(String)}.
   *
   * @param raw the raw integer text
   * @return the parsed {@link BigInteger}
   * @throws NumberFormatException if {@code raw} is malformed or exceeds length bounds
   */
  public static BigInteger parseBigInteger(final String raw) {
    return NumberUtils.parseBigInteger(raw);
  }

  /**
   * Parses an enum constant from plain text, attempting an exact
   * {@link Enum#valueOf(Class, String)} match first and falling back to
   * trimmed uppercase with hyphens replaced by underscores.
   *
   * @param raw  the raw enum text
   * @param type the enum class
   * @param <E>  the enum type
   * @return the matched enum constant
   * @throws IllegalArgumentException if {@code raw} is null or does not match any constant
   */
  public static <E extends Enum<E>> E parseEnum(final String raw, final Class<E> type) {
    if (raw == null || type == null) {
      throw new IllegalArgumentException("Invalid enum value");
    }

    try {
      return Enum.valueOf(type, raw);
    } catch (final IllegalArgumentException ignored) {
      final String normalized = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_');
      return Enum.valueOf(type, normalized);
    }
  }
}
