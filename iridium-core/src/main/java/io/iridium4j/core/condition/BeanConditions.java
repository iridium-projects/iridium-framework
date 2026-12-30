package io.iridium4j.core.condition;

import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.config.ConfigLookup;

import java.util.Locale;
import java.util.Optional;

/**
 * Runtime evaluators for declarative bean and route conditions generated from
 * {@link RequiresProperty}, {@link RequiresBean}, and
 * {@link RequiresMissingBean}.
 */
public final class BeanConditions {

  private BeanConditions() {
  }

  /**
   * Evaluates a {@link RequiresProperty} condition against configuration
   * resolved from {@code pool}.
   *
   * @param pool           the active bean pool
   * @param name           the configuration property key
   * @param havingValue    expected value, or empty string for truthy presence check
   * @param matchIfMissing whether an absent property satisfies the condition
   * @return {@code true} if the condition holds
   */
  public static boolean matchesProperty(
    final BeanPool pool,
    final String name,
    final String havingValue,
    final boolean matchIfMissing
  ) {
    final Optional<String> found = ConfigLookup.findValue(pool, name);
    if (found.isEmpty()) {
      return matchIfMissing;
    }

    final String value = found.get().trim();
    if (havingValue == null || havingValue.isEmpty()) {
      if (value.isEmpty()) {
        return false;
      }
      final Boolean normalized = parseBoolean(value);
      return normalized == null || normalized;
    }

    final String expected = havingValue.trim();
    final Boolean expectedBool = parseBoolean(expected);
    final Boolean actualBool = parseBoolean(value);
    if (expectedBool != null && actualBool != null) {
      return expectedBool.equals(actualBool);
    }

    return value.equalsIgnoreCase(expected);
  }

  /**
   * Evaluates a {@link RequiresBean} condition against {@code pool}.
   *
   * @param pool  the active bean pool
   * @param types required bean types
   * @return {@code true} if every type has an active bean in {@code pool}
   */
  public static boolean hasBeans(final BeanPool pool, final Class<?>... types) {
    if (pool == null || types == null) {
      return false;
    }
    for (final Class<?> type : types) {
      if (!pool.hasActiveBean(type)) {
        return false;
      }
    }
    return true;
  }

  /**
   * Evaluates a {@link RequiresMissingBean} condition against {@code pool}.
   *
   * @param pool  the active bean pool
   * @param types bean types that must be absent (excluding default beans)
   * @return {@code true} if none of {@code types} has an active non-default bean
   */
  public static boolean missingBeans(final BeanPool pool, final Class<?>... types) {
    if (pool == null || types == null) {
      return true;
    }
    for (final Class<?> type : types) {
      if (pool.hasActiveNonDefaultBean(type)) {
        return false;
      }
    }
    return true;
  }

  private static Boolean parseBoolean(final String value) {
    return switch (value.toLowerCase(Locale.ROOT)) {
      case "true", "yes", "on", "1" -> Boolean.TRUE;
      case "false", "no", "off", "0" -> Boolean.FALSE;
      default -> null;
    };
  }
}
