package io.iridium4j.core.util;

import io.iridium4j.core.annotation.Internal;
import io.iridium4j.core.result.Result;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

/**
 * Helpers for normalizing and inspecting URL-style and filesystem paths.
 */
@Internal
public final class PathUtils {

  private PathUtils() {
  }

  /**
   * Joins two path segments with a single separating slash.
   *
   * <p>Leading and trailing slashes on both inputs are collapsed so the result
   * always starts with {@code /} and never contains a doubled separator.
   *
   * @param prefix the leading path segment
   * @param path the trailing path segment
   * @return the joined path
   */
  public static String join(final String prefix, final String path) {
    final String head = StringUtils.trim(prefix, '/');
    final String tail = StringUtils.trim(path, '/');
    if (head.isEmpty()) {
      return tail.isEmpty() ? "/" : "/" + tail;
    }
    return tail.isEmpty() ? "/" + head : "/" + head + "/" + tail;
  }

  /**
   * Splits a path into its segments.
   *
   * <p>Trailing empty segments are preserved. A null, empty or root path yields
   * a single empty segment.
   *
   * @param path the path to split
   * @return the path segments
   */
  public static String[] segments(final String path) {
    if (path == null || path.isEmpty() || "/".equals(path)) {
      return new String[] {""};
    }
    final String normalized = normalize(path);
    int count = 1;
    for (int i = 0; i < normalized.length(); i++) {
      if (normalized.charAt(i) == '/') {
        count++;
      }
    }
    final String[] parts = new String[count];
    int part = 0;
    int start = 0;
    for (int i = 0; i < normalized.length(); i++) {
      if (normalized.charAt(i) == '/') {
        parts[part++] = normalized.substring(start, i);
        start = i + 1;
      }
    }
    parts[part] = normalized.substring(start);
    return parts;
  }

  /**
   * Extracts the name from a {@code {name}} path segment.
   *
   * @param segment the segment to inspect, may be {@code null}
   * @return the variable name, or {@code null} when the segment is not a variable
   */
  public static String variable(final String segment) {
    if (segment == null || segment.length() < 2
        || segment.charAt(0) != '{'
        || segment.charAt(segment.length() - 1) != '}') {
      return null;
    }
    return segment.substring(1, segment.length() - 1);
  }

  /**
   * Normalizes a path to start with {@code /} and have no trailing slash.
   *
   * <p>A null or empty path becomes {@code "/"}.
   *
   * @param path the path to normalize
   * @return the normalized path
   */
  public static String normalize(final String path) {
    if (path == null || path.isEmpty()) {
      return "/";
    }
    String normalized = path.charAt(0) == '/' ? path : "/" + path;
    if (normalized.length() > 1 && normalized.charAt(normalized.length() - 1) == '/') {
      normalized = normalized.substring(0, normalized.length() - 1);
    }
    return normalized;
  }

  /**
   * Removes any query string starting at the first {@code '?'}.
   *
   * @param path the path to inspect, may be {@code null}
   * @return the path without query string, or {@code "/"} when {@code null}
   */
  public static String stripQuery(final String path) {
    if (path == null) {
      return "/";
    }
    final int query = path.indexOf('?');
    return query < 0 ? path : path.substring(0, query);
  }

  /**
   * Converts a {@link Path} to a string using forward-slash separators.
   *
   * @param path the path to convert, may be {@code null}
   * @return the slash-normalized path string, or {@code null} when {@code null}
   */
  public static String toUnixPath(final Path path) {
    return path == null ? null : path.toString().replace('\\', '/');
  }

  /**
   * Strictly normalizes and percent-decodes an HTTP request path segment by
   * segment.
   *
   * <p>The query string is stripped, leading/trailing slashes are normalized,
   * and empty segments ({@code //}), dot segments ({@code .}, {@code ..}, raw
   * or percent-encoded), encoded slashes ({@code %2F}/{@code %2f}), NUL bytes
   * ({@code %00}), control characters ({@code < 0x20} or {@code 0x7F}),
   * incomplete or non-hex percent escapes, and invalid UTF-8 sequences are
   * rejected with an error message.
   *
   * @param rawPath the raw request path (may be {@code null} or contain a query string)
   * @return an {@link io.iridium4j.core.result.Ok} with the decoded normalized path
   *         and segments, or an {@link io.iridium4j.core.result.Err} describing the violation
   */
  public static Result<DecodedPath, String> decodePath(final String rawPath) {
    final String stripped = stripQuery(rawPath);
    if (stripped.isEmpty() || "/".equals(stripped)) {
      return Result.ok(new DecodedPath("/", new String[] {""}));
    }

    String normalized = stripped.charAt(0) == '/' ? stripped : "/" + stripped;
    if (normalized.contains("//")) {
      return Result.err("Path must not contain empty segments ('//')");
    }

    if (normalized.length() > 1 && normalized.charAt(normalized.length() - 1) == '/') {
      normalized = normalized.substring(0, normalized.length() - 1);
    }

    if (normalized.indexOf('%') < 0) {
      return decodeFastPath(normalized);
    }

    return decodePercentEncodedPath(normalized);
  }

  private static Result<DecodedPath, String> decodeFastPath(final String normalized) {
    for (int i = 0; i < normalized.length(); i++) {
      final char ch = normalized.charAt(i);
      if (ch < 0x20 || ch == 0x7F) {
        return Result.err("Path contains prohibited control character");
      }
    }

    final String[] parts = splitNormalized(normalized);
    for (int i = 1; i < parts.length; i++) {
      if (".".equals(parts[i]) || "..".equals(parts[i])) {
        return Result.err("Path must not contain dot segments");
      }
    }

    return Result.ok(new DecodedPath(normalized, parts));
  }

  private static Result<DecodedPath, String> decodePercentEncodedPath(final String normalized) {
    final String[] rawParts = splitNormalized(normalized);
    final String[] decodedParts = new String[rawParts.length];
    decodedParts[0] = "";

    final CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
      .onMalformedInput(CodingErrorAction.REPORT)
      .onUnmappableCharacter(CodingErrorAction.REPORT);

    final StringBuilder reconstructed = new StringBuilder(normalized.length());
    for (int i = 1; i < rawParts.length; i++) {
      final Result<String, String> segmentResult = decodeSegment(rawParts[i], decoder);
      if (segmentResult.isErr()) {
        return Result.err(segmentResult.unwrapErr());
      }

      final String segment = segmentResult.unwrap();
      if (".".equals(segment) || "..".equals(segment)) {
        return Result.err("Path must not contain dot segments");
      }

      decodedParts[i] = segment;
      reconstructed.append('/').append(segment);
    }

    return Result.ok(new DecodedPath(reconstructed.toString(), decodedParts));
  }

  private static Result<String, String> decodeSegment(
    final String rawSegment,
    final CharsetDecoder decoder
  ) {
    final int length = rawSegment.length();
    final StringBuilder out = new StringBuilder(length);
    byte[] scratch = null;
    int i = 0;

    while (i < length) {
      final char ch = rawSegment.charAt(i);
      if (ch != '%') {
        if (ch < 0x20 || ch == 0x7F) {
          return Result.err("Path contains prohibited control character");
        }
        out.append(ch);
        i++;
        continue;
      }

      if (scratch == null) {
        scratch = new byte[length / 3 + 1];
      }
      int byteCount = 0;
      while (i < length && rawSegment.charAt(i) == '%') {
        if (i + 2 >= length) {
          return Result.err("Incomplete percent-encoding in path");
        }
        final int high = hexDigit(rawSegment.charAt(i + 1));
        final int low = hexDigit(rawSegment.charAt(i + 2));
        if (high < 0 || low < 0) {
          return Result.err("Invalid hex escape in path");
        }
        final int value = (high << 4) | low;
        if (value == '/') {
          return Result.err("Encoded path separator ('%2F') is not permitted");
        }
        if (value == 0x00) {
          return Result.err("Encoded NUL byte ('%00') is not permitted");
        }
        scratch[byteCount++] = (byte) value;
        i += 3;
      }

      decoder.reset();
      final CharBuffer decoded;
      try {
        decoded = decoder.decode(ByteBuffer.wrap(scratch, 0, byteCount));
      } catch (final CharacterCodingException failure) {
        return Result.err("Malformed UTF-8 percent-encoding in path");
      }

      for (int j = 0; j < decoded.length(); j++) {
        final char decodedChar = decoded.charAt(j);
        if (decodedChar < 0x20 || decodedChar == 0x7F) {
          return Result.err("Decoded path contains prohibited control character");
        }
        out.append(decodedChar);
      }
    }

    return Result.ok(out.toString());
  }

  private static String[] splitNormalized(final String normalized) {
    int count = 1;
    for (int i = 0; i < normalized.length(); i++) {
      if (normalized.charAt(i) == '/') {
        count++;
      }
    }

    final String[] parts = new String[count];
    int part = 0;
    int start = 0;
    for (int i = 0; i < normalized.length(); i++) {
      if (normalized.charAt(i) == '/') {
        parts[part++] = normalized.substring(start, i);
        start = i + 1;
      }
    }
    parts[part] = normalized.substring(start);
    return parts;
  }

  private static int hexDigit(final char ch) {
    if (ch >= '0' && ch <= '9') {
      return ch - '0';
    }
    if (ch >= 'a' && ch <= 'f') {
      return ch - 'a' + 10;
    }
    if (ch >= 'A' && ch <= 'F') {
      return ch - 'A' + 10;
    }
    return -1;
  }

  /**
   * Normalized and percent-decoded representation of a request path together
   * with its pre-split segments (matching {@link #segments(String)}).
   *
   * @param path     the normalized decoded path starting with {@code /}
   * @param segments the split decoded segments with leading empty element
   */
  public record DecodedPath(String path, String[] segments) {
  }
}
