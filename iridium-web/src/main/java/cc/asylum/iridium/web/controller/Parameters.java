package cc.asylum.iridium.web.controller;

import cc.asylum.iridium.core.annotation.Internal;
import cc.asylum.iridium.core.util.StringUtils;
import cc.asylum.iridium.web.router.Request;

import java.util.List;

/**
 * Helper methods used by generated handler code to read request parameters.
 */
@Internal
public final class Parameters {

  private Parameters() {
  }

  /**
   * Reads a path variable, falling back to a default when absent.
   *
   * @param request the current request
   * @param name the variable name
   * @param defaultValue value returned when the variable is missing
   * @return the variable value or the default
   */
  public static String pathVariable(
    final Request request,
    final String name,
    final String defaultValue) {
    final String value = request.pathVariable(name);

    return value == null ? defaultValue : value;
  }

  /**
   * Reads the first value of a query parameter, falling back to a default.
   *
   * @param request the current request
   * @param name the parameter name
   * @param defaultValue value returned when the parameter is missing
   * @return the parameter value or the default
   */
  public static String query(
    final Request request,
    final String name,
    final String defaultValue) {
    final String value = request.query(name);

    return value == null ? defaultValue : value;
  }

  /**
   * Reads all values of a query parameter.
   *
   * @param request the current request
   * @param name the parameter name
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
   * @param request the current request
   * @param name the header name
   * @param defaultValue value returned when the header is missing
   * @return the header value or the default
   */
  public static String header(
    final Request request,
    final String name,
    final String defaultValue) {
    final String value = request.header(name);

    return value == null ? defaultValue : value;
  }

  /**
   * Reads all values of a header.
   *
   * @param request the current request
   * @param name the header name
   * @return the values, or an empty list when absent
   */
  public static List<String> headers(final Request request, final String name) {
    return request.headers(name);
  }

  /**
   * Reads a cookie value from the {@code Cookie} header, falling back to a
   * default when absent.
   *
   * @param request the current request
   * @param name the cookie name
   * @param defaultValue value returned when the cookie is missing
   * @return the cookie value or the default
   */
  public static String cookie(
    final Request request,
    final String name,
    final String defaultValue) {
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

}
