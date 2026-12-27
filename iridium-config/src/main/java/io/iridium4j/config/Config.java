package io.iridium4j.config;

import io.iridium4j.core.result.Result;
import io.iridium4j.core.util.ClassLoaderUtils;
import io.iridium4j.core.util.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * Static access to the process-wide application configuration, delegating to a
 * lazily loaded {@link Environment}.
 */
public final class Config {

  private static final Object LOCK = new Object();
  private static volatile Environment current;
  private static String[] args = new String[0];
  private static Map<String, String> overrides = Map.of();

  private Config() {
  }

  /**
   * Records the command-line arguments used to load the process-wide
   * configuration.
   *
   * @param args the command-line arguments
   */
  public static void prepare(final String[] args) {
    synchronized (LOCK) {
      if (current != null) {
        return;
      }

      Config.args = args == null ? new String[0] : args.clone();
    }
  }

  /**
   * Returns the process-wide {@link Environment}, loading it lazily on first
   * access.
   *
   * @return the process-wide environment
   */
  public static Environment environment() {
    final Environment resolved = current;
    if (resolved != null) {
      return resolved;
    }

    synchronized (LOCK) {
      if (current == null) {
        current = Environment.load(ClassLoaderUtils.current(Config.class), args, overrides);
      }
      return current;
    }
  }

  /**
   * Clears cached configuration sources, arguments, and overrides so the next
   * lookup reloads from scratch. Primarily intended for tests.
   */
  public static void reset() {
    synchronized (LOCK) {
      current = null;
      args = new String[0];
      overrides = Map.of();
    }
  }

  /**
   * Applies highest-precedence configuration overrides (including
   * {@code iridium.profiles}) and clears the cached sources so the next lookup
   * reloads with them. Primarily intended for tests.
   *
   * @param values the override key/value pairs, or {@code null} to clear
   */
  public static void override(final Map<String, String> values) {
    synchronized (LOCK) {
      overrides = values == null || values.isEmpty() ? Map.of() : Map.copyOf(values);
      current = null;
    }
  }

  /**
   * Captures the current configuration state so it can be restored later.
   * Primarily intended for tests.
   *
   * @return an opaque snapshot of the current state
   */
  public static Snapshot snapshot() {
    synchronized (LOCK) {
      return new Snapshot(current, args.clone(), overrides);
    }
  }

  /**
   * Restores configuration state previously captured by {@link #snapshot()}.
   * Primarily intended for tests.
   *
   * @param snapshot the snapshot to restore
   */
  public static void restore(final Snapshot snapshot) {
    Objects.requireNonNull(snapshot, "snapshot");
    synchronized (LOCK) {
      current = snapshot.environment;
      args = snapshot.args.clone();
      overrides = snapshot.overrides;
    }
  }

  /**
   * Opaque snapshot of {@link Config}'s cached state, arguments, and overrides.
   */
  public static final class Snapshot {
    private final Environment environment;
    private final String[] args;
    private final Map<String, String> overrides;

    private Snapshot(
        final Environment environment,
        final String[] args,
        final Map<String, String> overrides
    ) {
      this.environment = environment;
      this.args = args;
      this.overrides = overrides;
    }
  }

  /**
   * Returns whether a value is defined for the key.
   *
   * @param key the configuration key
   * @return {@code true} when the key has a value
   */
  public static boolean has(final String key) {
    return environment().has(key);
  }

  /**
   * Returns whether any key under the prefix is defined.
   *
   * @param prefix the configuration key prefix
   * @return {@code true} when at least one key matches the prefix
   */
  public static boolean present(final String prefix) {
    return environment().present(prefix);
  }

  /**
   * Returns the raw string value for the key.
   *
   * @param key the configuration key
   * @return the value, or {@code null} when the key is absent
   */
  public static String find(final String key) {
    return environment().find(key);
  }

  /**
   * Reads a required string value.
   *
   * @param key the configuration key
   * @return the value, or a missing-key error
   */
  public static Result<String, ConfigError> string(final String key) {
    return environment().string(key);
  }

  /**
   * Reads a string value, falling back when the key is absent.
   *
   * @param key      the configuration key
   * @param fallback the value used when the key is absent
   * @return the configured or fallback value
   */
  public static Result<String, ConfigError> string(final String key, final String fallback) {
    return environment().string(key, fallback);
  }

  /**
   * Reads a required integer value.
   *
   * @param key the configuration key
   * @return the parsed value, or an error
   */
  public static Result<Integer, ConfigError> integer(final String key) {
    return environment().integer(key);
  }

  /**
   * Reads an integer value, falling back when the key is absent.
   *
   * @param key      the configuration key
   * @param fallback the value used when the key is absent
   * @return the parsed or fallback value
   */
  public static Result<Integer, ConfigError> integer(final String key, final int fallback) {
    return environment().integer(key, fallback);
  }

  /**
   * Reads a required {@code long} value.
   *
   * @param key the configuration key
   * @return the parsed value, or an error
   */
  public static Result<Long, ConfigError> longValue(final String key) {
    return environment().longValue(key);
  }

  /**
   * Reads a {@code long} value, falling back when the key is absent.
   *
   * @param key      the configuration key
   * @param fallback the value used when the key is absent
   * @return the parsed or fallback value
   */
  public static Result<Long, ConfigError> longValue(final String key, final long fallback) {
    return environment().longValue(key, fallback);
  }

  /**
   * Reads a required {@code double} value.
   *
   * @param key the configuration key
   * @return the parsed value, or an error
   */
  public static Result<Double, ConfigError> doubleValue(final String key) {
    return environment().doubleValue(key);
  }

  /**
   * Reads a {@code double} value, falling back when the key is absent.
   *
   * @param key      the configuration key
   * @param fallback the value used when the key is absent
   * @return the parsed or fallback value
   */
  public static Result<Double, ConfigError> doubleValue(final String key, final double fallback) {
    return environment().doubleValue(key, fallback);
  }

  /**
   * Reads a required {@code float} value.
   *
   * @param key the configuration key
   * @return the parsed value, or an error
   */
  public static Result<Float, ConfigError> floatValue(final String key) {
    return environment().floatValue(key);
  }

  /**
   * Reads a {@code float} value, falling back when the key is absent.
   *
   * @param key      the configuration key
   * @param fallback the value used when the key is absent
   * @return the parsed or fallback value
   */
  public static Result<Float, ConfigError> floatValue(final String key, final float fallback) {
    return environment().floatValue(key, fallback);
  }

  /**
   * Reads a required {@code short} value.
   *
   * @param key the configuration key
   * @return the parsed value, or an error
   */
  public static Result<Short, ConfigError> shortValue(final String key) {
    return environment().shortValue(key);
  }

  /**
   * Reads a {@code short} value, falling back when the key is absent.
   *
   * @param key      the configuration key
   * @param fallback the value used when the key is absent
   * @return the parsed or fallback value
   */
  public static Result<Short, ConfigError> shortValue(final String key, final short fallback) {
    return environment().shortValue(key, fallback);
  }

  /**
   * Reads a required {@code byte} value.
   *
   * @param key the configuration key
   * @return the parsed value, or an error
   */
  public static Result<Byte, ConfigError> byteValue(final String key) {
    return environment().byteValue(key);
  }

  /**
   * Reads a {@code byte} value, falling back when the key is absent.
   *
   * @param key      the configuration key
   * @param fallback the value used when the key is absent
   * @return the parsed or fallback value
   */
  public static Result<Byte, ConfigError> byteValue(final String key, final byte fallback) {
    return environment().byteValue(key, fallback);
  }

  /**
   * Reads a required boolean value.
   *
   * @param key the configuration key
   * @return the parsed value, or an error
   */
  public static Result<Boolean, ConfigError> bool(final String key) {
    return environment().bool(key);
  }

  /**
   * Reads a boolean value, falling back when the key is absent.
   *
   * @param key      the configuration key
   * @param fallback the value used when the key is absent
   * @return the parsed or fallback value
   */
  public static Result<Boolean, ConfigError> bool(final String key, final boolean fallback) {
    return environment().bool(key, fallback);
  }

  /**
   * Parses a boolean value.
   *
   * <p>Recognizes {@code true/yes/on/1} and {@code false/no/off/0},
   * case-insensitively and ignoring surrounding whitespace.
   *
   * @param value the raw value
   * @return the parsed value, or an error when the value is blank or unrecognized
   */
  public static Result<Boolean, ConfigError> parseBool(final String value) {
    if (StringUtils.blank(value)) {
      return Result.err(ConfigError.of("Invalid boolean. Value can't be blank or null"));
    }

    final Boolean parsed = StringUtils.truthy(value);

    return parsed == null
      ? Result.err(ConfigError.of("Invalid boolean '" + value + "'"))
      : Result.ok(parsed);
  }

  /**
   * Reads a required enum value.
   *
   * @param key  the configuration key
   * @param type the enum type
   * @param <E>  the enum type
   * @return the parsed constant, or an error
   */
  public static <E extends Enum<E>> Result<E, ConfigError> enumeration(
      final String key,
      final Class<E> type
  ) {
    return environment().enumeration(key, type);
  }

  /**
   * Reads an enum value, falling back when the key is absent.
   *
   * @param key      the configuration key
   * @param type     the enum type
   * @param fallback the constant used when the key is absent
   * @param <E>      the enum type
   * @return the parsed or fallback constant
   */
  public static <E extends Enum<E>> Result<E, ConfigError> enumeration(
      final String key,
      final Class<E> type,
      final E fallback
  ) {
    return environment().enumeration(key, type, fallback);
  }

  /**
   * Parses an enum constant by name, ignoring case.
   *
   * @param value the raw value
   * @param type  the enum type
   * @param <E>   the enum type
   * @return the matching constant, or an error
   */
  public static <E extends Enum<E>> Result<E, ConfigError> parseEnum(
      final String value,
      final Class<E> type
  ) {
    for (final E constant : type.getEnumConstants()) {
      if (constant.name().equalsIgnoreCase(value.trim())) {
        return Result.ok(constant);
      }
    }
    return Result.err(ConfigError.of("No enum constant " + type.getSimpleName() + "." + value));
  }

  /**
   * Parses an integer value.
   *
   * @param value the raw value
   * @return the parsed value, or an error
   */
  public static Result<Integer, ConfigError> parseInt(final String value) {
    return parse(value, Integer::parseInt);
  }

  /**
   * Parses a {@code long} value.
   *
   * @param value the raw value
   * @return the parsed value, or an error
   */
  public static Result<Long, ConfigError> parseLong(final String value) {
    return parse(value, Long::parseLong);
  }

  /**
   * Parses a {@code double} value.
   *
   * @param value the raw value
   * @return the parsed value, or an error
   */
  public static Result<Double, ConfigError> parseDouble(final String value) {
    return parse(value, Double::parseDouble);
  }

  /**
   * Parses a {@code float} value.
   *
   * @param value the raw value
   * @return the parsed value, or an error
   */
  public static Result<Float, ConfigError> parseFloat(final String value) {
    return parse(value, Float::parseFloat);
  }

  /**
   * Parses a {@code short} value.
   *
   * @param value the raw value
   * @return the parsed value, or an error
   */
  public static Result<Short, ConfigError> parseShort(final String value) {
    return parse(value, Short::parseShort);
  }

  /**
   * Parses a {@code byte} value.
   *
   * @param value the raw value
   * @return the parsed value, or an error
   */
  public static Result<Byte, ConfigError> parseByte(final String value) {
    return parse(value, Byte::parseByte);
  }

  /**
   * Reads a list from either indexed entries ({@code key[0]}, {@code key[1]},
   * ...) or a comma-separated value.
   *
   * @param key     the configuration key
   * @param convert converts each raw item
   * @param <T>     the item type
   * @return the list, or an error
   */
  public static <T> Result<List<T>, ConfigError> list(
      final String key,
      final Function<String, Result<T, ConfigError>> convert
  ) {
    return environment().list(key, convert);
  }

  /**
   * Reads a list built from consecutive indexed entries using a factory.
   *
   * @param prefix  the configuration key prefix
   * @param factory creates an item for each index
   * @param <T>     the item type
   * @return the list, or an error
   */
  public static <T> Result<List<T>, ConfigError> indexed(
      final String prefix,
      final Function<Integer, Result<T, ConfigError>> factory
  ) {
    return environment().indexed(prefix, factory);
  }

  /**
   * Reads a map from the direct children of a prefix.
   *
   * @param prefix  the configuration key prefix
   * @param convert converts each raw child value
   * @param <T>     the value type
   * @return the map, or an error
   */
  public static <T> Result<Map<String, T>, ConfigError> map(
      final String prefix,
      final Function<String, Result<T, ConfigError>> convert
  ) {
    return environment().map(prefix, convert);
  }

  /**
   * Returns a missing-key error for the key.
   *
   * @param key the configuration key
   * @param <T> the expected value type
   * @return a failed result describing the missing key
   */
  public static <T> Result<T, ConfigError> missing(final String key) {
    return Result.err(ConfigError.missing(key));
  }

  private static <T> Result<T, ConfigError> parse(
      final String value,
      final Function<String, T> parser
  ) {
    try {
      return Result.ok(parser.apply(value.trim()));
    } catch (final RuntimeException exception) {
      return Result.err(ConfigError.of("Invalid value '" + value + "'"));
    }
  }
}
