package io.iridium4j.config.source;

import java.util.List;
import java.util.Locale;

/**
 * Helpers for joining, canonicalizing and translating configuration keys,
 * including their environment variable forms.
 */
public final class Keys {

  private Keys() {
  }

  /**
   * Joins a key prefix and child name with a dot separator.
   *
   * @param prefix the leading key prefix, may be {@code null} or empty
   * @param name   the child key name, may be {@code null} or empty
   * @return the joined key, or whichever segment is non-empty
   */
  public static String join(
      final String prefix,
      final String name) {
    if (prefix == null || prefix.isEmpty()) {
      return name;
    }
    if (name == null || name.isEmpty()) {
      return prefix;
    }
    return prefix + "." + name;
  }

  /**
   * Converts a configuration key into its relaxed canonical form by removing
   * dashes and underscores and lowercasing letters while preserving dots and
   * index brackets.
   *
   * @param key the configuration key to canonicalize
   * @return the canonicalized key
   */
  public static String canonical(final String key) {
    final StringBuilder out = new StringBuilder(key.length());
    for (int i = 0; i < key.length(); i++) {
      final char c = key.charAt(i);
      if (c == '-' || c == '_') {
        continue;
      }
      if (c == '.' || c == '[' || c == ']') {
        out.append(c);
      } else {
        out.append(Character.toLowerCase(c));
      }
    }
    return out.toString();
  }

  /**
   * Produces uppercase environment variable candidate names for a configuration
   * key, including separated and compact forms when they differ.
   *
   * @param key the configuration key
   * @return an immutable list of candidate environment variable names
   */
  public static List<String> envCandidates(final String key) {
    final String separated = separate(key).toUpperCase(Locale.ROOT);
    final String compact = compact(key).toUpperCase(Locale.ROOT);
    if (separated.equals(compact)) {
      return List.of(separated);
    }
    return List.of(separated, compact);
  }

  /**
   * Translates a dotted, kebab-case, or camelCase key into an
   * underscore-separated form suitable for environment variable matching.
   *
   * @param key the configuration key
   * @return the underscore-separated key
   */
  public static String separate(final String key) {
    final StringBuilder out = new StringBuilder();
    for (int i = 0; i < key.length(); i++) {
      final char c = key.charAt(i);
      if (c == '.' || c == '-' || c == '_') {
        appendUnderscore(out);
        continue;
      }
      if (Character.isUpperCase(c) && out.length() > 0 && out.charAt(out.length() - 1) != '_') {
        out.append('_');
      }
      out.append(c);
    }
    return out.toString();
  }

  private static String compact(final String key) {
    final StringBuilder out = new StringBuilder();
    for (int i = 0; i < key.length(); i++) {
      final char c = key.charAt(i);
      if (c == '-') {
        continue;
      }
      if (c == '.' || c == '_') {
        appendUnderscore(out);
        continue;
      }
      out.append(c);
    }
    return out.toString();
  }

  private static void appendUnderscore(final StringBuilder out) {
    if (out.length() == 0 || out.charAt(out.length() - 1) != '_') {
      out.append('_');
    }
  }
}
