package io.iridium4j.log;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.config.Configurator;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Programmatic entry point for adjusting Log4j 2 logger levels at runtime.
 */
public final class LogLevels {

  private static final String ROOT_LOGGER = "root";

  private LogLevels() {
  }

  /**
   * Parses a level name case-insensitively, accepting standard Log4j levels as
   * well as the {@code WARNING} and {@code NONE} aliases.
   *
   * @param value the raw level name
   * @return the matching Log4j level, or empty when blank or unrecognized
   */
  public static Optional<Level> parse(final String value) {
    if (value == null) {
      return Optional.empty();
    }

    final String normalized = value.trim().toUpperCase(Locale.ROOT);
    if (normalized.isEmpty()) {
      return Optional.empty();
    }

    return switch (normalized) {
      case "WARNING" -> Optional.of(Level.WARN);
      case "NONE" -> Optional.of(Level.OFF);
      default -> Optional.ofNullable(Level.getLevel(normalized));
    };
  }

  /**
   * Sets the root logger level when {@code level} is a valid level name.
   *
   * @param level the level name
   */
  public static void setRoot(final String level) {
    parse(level).ifPresent(Configurator::setRootLevel);
  }

  /**
   * Sets the level for a single logger. Passing {@code "root"} (any case) or a
   * blank name updates the root logger.
   *
   * @param loggerName the logger name or {@code "root"}
   * @param level the level name
   */
  public static void set(final String loggerName, final String level) {
    parse(level).ifPresent(parsed -> {
      if (loggerName == null || loggerName.isBlank() || ROOT_LOGGER.equalsIgnoreCase(loggerName.trim())) {
        Configurator.setRootLevel(parsed);
      } else {
        Configurator.setLevel(loggerName.trim(), parsed);
      }
    });
  }

  /**
   * Applies a root level and a map of per-logger levels to Log4j 2.
   *
   * <p>An explicit {@code rootLevel} takes precedence over a {@code "root"}
   * entry inside {@code loggerLevels}. Blank or unrecognized level names are
   * ignored.
   *
   * @param rootLevel the root level name, or {@code null}
   * @param loggerLevels per-logger level names, or {@code null}
   */
  public static void apply(final String rootLevel, final Map<String, String> loggerLevels) {
    Level resolvedRoot = parse(rootLevel).orElse(null);
    final Map<String, Level> resolvedLoggers = new LinkedHashMap<>();

    if (loggerLevels != null) {
      for (final Map.Entry<String, String> entry : loggerLevels.entrySet()) {
        final String name = entry.getKey();
        final Level parsed = parse(entry.getValue()).orElse(null);
        if (parsed == null) {
          continue;
        }

        if (name == null || name.isBlank() || ROOT_LOGGER.equalsIgnoreCase(name.trim())) {
          if (resolvedRoot == null) {
            resolvedRoot = parsed;
          }
        } else {
          resolvedLoggers.put(name.trim(), parsed);
        }
      }
    }

    if (resolvedRoot != null) {
      Configurator.setRootLevel(resolvedRoot);
    }

    if (!resolvedLoggers.isEmpty()) {
      Configurator.setLevel(resolvedLoggers);
    }
  }

  /**
   * Flushes and shuts down the Log4j 2 logging subsystem.
   *
   * <p>Iridium disables Log4j 2's built-in JVM shutdown hook so lifecycle
   * participants can continue logging during shutdown, and invokes this method
   * once shutdown orchestration completes.
   */
  public static void shutdown() {
    LogManager.shutdown();
  }
}
