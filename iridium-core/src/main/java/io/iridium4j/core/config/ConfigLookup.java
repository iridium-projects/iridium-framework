package io.iridium4j.core.config;

import io.iridium4j.core.annotation.Internal;
import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.util.ServiceUtils;

import java.util.Optional;

/**
 * Minimal configuration lookup SPI for framework modules that do not depend on
 * {@code iridium-config}.
 *
 * <p>Implementations are discovered via {@link java.util.ServiceLoader}.
 */
@Internal
public interface ConfigLookup {

  /**
   * Reads a string value, returning the fallback when absent.
   *
   * @param key      the configuration key
   * @param fallback the default value
   * @return the resolved string value
   */
  String string(final String key, final String fallback);

  /**
   * Reads an integer value, returning the fallback when absent.
   *
   * @param key      the configuration key
   * @param fallback the default value
   * @return the resolved integer value
   */
  int integer(final String key, final int fallback);

  /**
   * Reads a boolean value, returning the fallback when absent.
   *
   * @param key      the configuration key
   * @param fallback the default value
   * @return the resolved boolean value
   */
  boolean bool(final String key, final boolean fallback);

  /**
   * Looks up a raw string configuration value scoped to {@code pool}.
   *
   * @param pool the active bean pool (may be {@code null})
   * @param key  the configuration key
   * @return the raw value, or {@link Optional#empty()} when absent
   */
  default Optional<String> find(final BeanPool pool, final String key) {
    return Optional.ofNullable(this.string(key, null));
  }

  /**
   * Looks up a raw string configuration value scoped to {@code pool} using the
   * first discovered {@link ConfigLookup} provider.
   *
   * @param pool the active bean pool (may be {@code null})
   * @param key  the configuration key
   * @return the raw value, or {@link Optional#empty()} when absent
   */
  static Optional<String> findValue(final BeanPool pool, final String key) {
    return ServiceUtils.findFirst(ConfigLookup.class)
      .flatMap(lookup -> lookup.find(pool, key));
  }

  /**
   * Resolves {@code ${key}} and {@code ${key:default}} placeholders in
   * {@code template} against configuration scoped to {@code pool}.
   *
   * <p>When a placeholder specifies a default value and the configured value is
   * absent or blank, the default value is used. When a placeholder has no
   * default value and the property is absent, an {@link IllegalStateException}
   * is thrown.
   *
   * @param pool     the active bean pool (may be {@code null})
   * @param template the template string to expand
   * @return the expanded string
   * @throws IllegalStateException if a placeholder is malformed or a required property is missing
   */
  static String resolvePlaceholders(final BeanPool pool, final String template) {
    if (template == null || !template.contains("${")) {
      return template;
    }

    final StringBuilder out = new StringBuilder(template.length());
    int cursor = 0;
    while (cursor < template.length()) {
      final int start = template.indexOf("${", cursor);
      if (start < 0) {
        out.append(template, cursor, template.length());
        break;
      }
      out.append(template, cursor, start);

      final int end = template.indexOf('}', start + 2);
      if (end < 0) {
        throw new IllegalStateException("Unclosed placeholder in '" + template + "'");
      }

      final String body = template.substring(start + 2, end);
      final int colon = body.indexOf(':');
      final String key = (colon >= 0 ? body.substring(0, colon) : body).trim();
      final boolean hasDefault = colon >= 0;
      final String defaultValue = hasDefault ? body.substring(colon + 1) : null;

      if (key.isEmpty()) {
        throw new IllegalStateException("Empty placeholder key in '" + template + "'");
      }

      final Optional<String> found = findValue(pool, key);
      if (found.isPresent() && (!hasDefault || !found.get().isBlank())) {
        out.append(found.get());
      } else if (hasDefault) {
        out.append(defaultValue);
      } else {
        throw new IllegalStateException(
          "Missing required configuration property '" + key + "' in placeholder '" + template + "'"
        );
      }

      cursor = end + 1;
    }

    return out.toString();
  }

  /**
   * Reads a string value using the first discovered {@link ConfigLookup}
   * provider, falling back when none is present.
   *
   * @param key      the configuration key
   * @param fallback the default value
   * @return the resolved string value
   */
  static String readString(final String key, final String fallback) {
    return ServiceUtils.findFirst(ConfigLookup.class)
      .map(lookup -> lookup.string(key, fallback))
      .orElse(fallback);
  }

  /**
   * Reads an integer value using the first discovered {@link ConfigLookup}
   * provider, falling back when none is present.
   *
   * @param key      the configuration key
   * @param fallback the default value
   * @return the resolved integer value
   */
  static int readInt(final String key, final int fallback) {
    return ServiceUtils.findFirst(ConfigLookup.class)
      .map(lookup -> lookup.integer(key, fallback))
      .orElse(fallback);
  }

  /**
   * Reads a boolean value using the first discovered {@link ConfigLookup}
   * provider, falling back when none is present.
   *
   * @param key      the configuration key
   * @param fallback the default value
   * @return the resolved boolean value
   */
  static boolean readBool(final String key, final boolean fallback) {
    return ServiceUtils.findFirst(ConfigLookup.class)
      .map(lookup -> lookup.bool(key, fallback))
      .orElse(fallback);
  }
}
