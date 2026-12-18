package cc.asylum.iridium.config;

import cc.asylum.iridium.config.source.Sources;
import cc.asylum.iridium.core.result.Result;
import cc.asylum.iridium.core.util.Strings;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.function.Function;

/**
 * Static access to the application configuration, loaded from command-line
 * arguments, environment variables, system properties and classpath files.
 */
public final class Config {

  private static final Object LOCK = new Object();
  private static volatile Result<Sources, ConfigError> loaded;
  private static String[] args = new String[0];

  private Config() {
  }

  /**
   * Records the command-line arguments used to load the configuration.
   *
   * @param args the command-line arguments
   */
  public static void prepare(final String[] args) {
    synchronized (LOCK) {
      if (loaded != null) {
        return;
      }

      Config.args = args == null ? new String[0] : args.clone();
    }
  }

  /**
   * Returns whether a value is defined for the key.
   *
   * @param key the configuration key
   * @return {@code true} when the key has a value
   */
  public static boolean has(final String key) {
    final Result<Sources, ConfigError> sources = sources();
    return sources.isOk() && sources.unwrap().has(key);
  }

  /**
   * Returns whether any key under the prefix is defined.
   *
   * @param prefix the configuration key prefix
   * @return {@code true} when at least one key matches the prefix
   */
  public static boolean present(final String prefix) {
    final Result<Sources, ConfigError> sources = sources();
    return sources.isOk() && sources.unwrap().present(prefix);
  }

  /**
   * Returns the raw string value for the key.
   *
   * @param key the configuration key
   * @return the value, or {@code null} when the key is absent
   */
  public static String find(final String key) {
    final Result<Sources, ConfigError> sources = sources();
    return sources.isOk() ? sources.unwrap().get(key) : null;
  }

  /**
   * Reads a required string value.
   *
   * @param key the configuration key
   * @return the value, or a missing-key error
   */
  public static Result<String, ConfigError> string(final String key) {
    return required(key, Result::ok);
  }

  /**
   * Reads a string value, falling back when the key is absent.
   *
   * @param key the configuration key
   * @param fallback the value used when the key is absent
   * @return the configured or fallback value
   */
  public static Result<String, ConfigError> string(final String key, final String fallback) {
    return orElse(key, fallback, Result::ok);
  }

  /**
   * Reads a required integer value.
   *
   * @param key the configuration key
   * @return the parsed value, or an error
   */
  public static Result<Integer, ConfigError> integer(final String key) {
    return required(key, Config::parseInt);
  }

  /**
   * Reads an integer value, falling back when the key is absent.
   *
   * @param key the configuration key
   * @param fallback the value used when the key is absent
   * @return the parsed or fallback value
   */
  public static Result<Integer, ConfigError> integer(final String key, final int fallback) {
    return orElse(key, fallback, Config::parseInt);
  }

  /**
   * Reads a required {@code long} value.
   *
   * @param key the configuration key
   * @return the parsed value, or an error
   */
  public static Result<Long, ConfigError> longValue(final String key) {
    return required(key, Config::parseLong);
  }

  /**
   * Reads a {@code long} value, falling back when the key is absent.
   *
   * @param key the configuration key
   * @param fallback the value used when the key is absent
   * @return the parsed or fallback value
   */
  public static Result<Long, ConfigError> longValue(final String key, final long fallback) {
    return orElse(key, fallback, Config::parseLong);
  }

  /**
   * Reads a required {@code double} value.
   *
   * @param key the configuration key
   * @return the parsed value, or an error
   */
  public static Result<Double, ConfigError> doubleValue(final String key) {
    return required(key, Config::parseDouble);
  }

  /**
   * Reads a {@code double} value, falling back when the key is absent.
   *
   * @param key the configuration key
   * @param fallback the value used when the key is absent
   * @return the parsed or fallback value
   */
  public static Result<Double, ConfigError> doubleValue(final String key, final double fallback) {
    return orElse(key, fallback, Config::parseDouble);
  }

  /**
   * Reads a required {@code float} value.
   *
   * @param key the configuration key
   * @return the parsed value, or an error
   */
  public static Result<Float, ConfigError> floatValue(final String key) {
    return required(key, Config::parseFloat);
  }

  /**
   * Reads a {@code float} value, falling back when the key is absent.
   *
   * @param key the configuration key
   * @param fallback the value used when the key is absent
   * @return the parsed or fallback value
   */
  public static Result<Float, ConfigError> floatValue(final String key, final float fallback) {
    return orElse(key, fallback, Config::parseFloat);
  }

  /**
   * Reads a required {@code short} value.
   *
   * @param key the configuration key
   * @return the parsed value, or an error
   */
  public static Result<Short, ConfigError> shortValue(final String key) {
    return required(key, Config::parseShort);
  }

  /**
   * Reads a {@code short} value, falling back when the key is absent.
   *
   * @param key the configuration key
   * @param fallback the value used when the key is absent
   * @return the parsed or fallback value
   */
  public static Result<Short, ConfigError> shortValue(final String key, final short fallback) {
    return orElse(key, fallback, Config::parseShort);
  }

  /**
   * Reads a required {@code byte} value.
   *
   * @param key the configuration key
   * @return the parsed value, or an error
   */
  public static Result<Byte, ConfigError> byteValue(final String key) {
    return required(key, Config::parseByte);
  }

  /**
   * Reads a {@code byte} value, falling back when the key is absent.
   *
   * @param key the configuration key
   * @param fallback the value used when the key is absent
   * @return the parsed or fallback value
   */
  public static Result<Byte, ConfigError> byteValue(final String key, final byte fallback) {
    return orElse(key, fallback, Config::parseByte);
  }

  /**
   * Reads a required boolean value.
   *
   * @param key the configuration key
   * @return the parsed value, or an error
   */
  public static Result<Boolean, ConfigError> bool(final String key) {
    return required(key, Config::parseBool);
  }

  /**
   * Reads a boolean value, falling back when the key is absent.
   *
   * @param key the configuration key
   * @param fallback the value used when the key is absent
   * @return the parsed or fallback value
   */
  public static Result<Boolean, ConfigError> bool(final String key, final boolean fallback) {
    return orElse(key, fallback, Config::parseBool);
  }

  /**
   * Parses a boolean value.
   *
   * @param value the raw value
   * @return the parsed value, or an error when the value is blank
   */
  public static Result<Boolean, ConfigError> parseBool(final String value) {
    if (value == null || value.isEmpty() || value.isBlank()) {
      return Result.err(ConfigError.of("Invalid boolean. Value can't be blank or null"));
    }

    final Boolean parsed = Boolean.valueOf(value);

    return parsed == null
        ? Result.err(ConfigError.of("Invalid boolean '" + value + "'"))
        : Result.ok(parsed);
  }

  /**
   * Reads a required enum value.
   *
   * @param key the configuration key
   * @param type the enum type
   * @param <E> the enum type
   * @return the parsed constant, or an error
   */
  public static <E extends Enum<E>> Result<E, ConfigError> enumeration(
      final String key,
      final Class<E> type) {
    return required(key, value -> parseEnum(value, type));
  }

  /**
   * Reads an enum value, falling back when the key is absent.
   *
   * @param key the configuration key
   * @param type the enum type
   * @param fallback the constant used when the key is absent
   * @param <E> the enum type
   * @return the parsed or fallback constant
   */
  public static <E extends Enum<E>> Result<E, ConfigError> enumeration(
      final String key,
      final Class<E> type,
      final E fallback) {
    return orElse(key, fallback, value -> parseEnum(value, type));
  }

  /**
   * Parses an enum constant by name, ignoring case.
   *
   * @param value the raw value
   * @param type the enum type
   * @param <E> the enum type
   * @return the matching constant, or an error
   */
  public static <E extends Enum<E>> Result<E, ConfigError> parseEnum(
      final String value,
      final Class<E> type) {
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
   * @param key the configuration key
   * @param convert converts each raw item
   * @param <T> the item type
   * @return the list, or an error
   */
  public static <T> Result<List<T>, ConfigError> list(
      final String key,
      final Function<String, Result<T, ConfigError>> convert) {
    return sources().flatMap(loaded -> readList(loaded, key, convert));
  }

  /**
   * Reads a list built from consecutive indexed entries using a factory.
   *
   * @param prefix the configuration key prefix
   * @param factory creates an item for each index
   * @param <T> the item type
   * @return the list, or an error
   */
  public static <T> Result<List<T>, ConfigError> indexed(
      final String prefix,
      final Function<Integer, Result<T, ConfigError>> factory) {
    return sources().flatMap(loaded -> {
      final List<Result<T, ConfigError>> items = new ArrayList<>();
      for (int i = 0; loaded.hasIndex(prefix, i); i++) {
        items.add(factory.apply(i));
      }
      return sequence(items);
    });
  }

  /**
   * Reads a map from the direct children of a prefix.
   *
   * @param prefix the configuration key prefix
   * @param convert converts each raw child value
   * @param <T> the value type
   * @return the map, or an error
   */
  public static <T> Result<Map<String, T>, ConfigError> map(
      final String prefix,
      final Function<String, Result<T, ConfigError>> convert) {
    return sources().flatMap(loaded -> {
      final Map<String, T> result = new LinkedHashMap<>();
      for (final Map.Entry<String, String> entry : loaded.children(prefix).entrySet()) {
        final Result<T, ConfigError> value = convert.apply(entry.getValue());
        if (value.isErr()) {
          return Result.err(value.unwrapErr());
        }
        result.put(entry.getKey(), value.unwrap());
      }
      return Result.ok(Map.copyOf(result));
    });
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

  private static <T> Result<List<T>, ConfigError> readList(
      final Sources loaded,
      final String key,
      final Function<String, Result<T, ConfigError>> convert) {
    if (loaded.hasIndex(key, 0)) {
      final List<Result<T, ConfigError>> indexed = new ArrayList<>();
      for (int i = 0; loaded.hasIndex(key, i); i++) {
        final String indexedKey = key + "[" + i + "]";
        final String raw = loaded.get(indexedKey);
        indexed.add(raw == null
            ? Result.err(ConfigError.missing(indexedKey))
            : convert.apply(raw).mapErr(error -> ConfigError.invalid(indexedKey, raw)));
      }
      return sequence(indexed);
    }

    final String raw = loaded.get(key);
    if (raw == null || raw.isEmpty()) {
      return Result.ok(List.of());
    }

    final List<Result<T, ConfigError>> items = new ArrayList<>();
    for (final String trimmed : Strings.split(raw, ',')) {
      items.add(convert.apply(trimmed).mapErr(error -> ConfigError.invalid(key, trimmed)));
    }
    return sequence(items);
  }

  private static <T> Result<List<T>, ConfigError> sequence(final List<Result<T, ConfigError>> items) {
    final List<T> values = new ArrayList<>();
    for (final Result<T, ConfigError> item : items) {
      if (item.isErr()) {
        return Result.err(item.unwrapErr());
      }
      values.add(item.unwrap());
    }
    return Result.ok(List.copyOf(values));
  }

  private static <T> Result<T, ConfigError> required(
      final String key,
      final Function<String, Result<T, ConfigError>> parse) {
    return sources().flatMap(loaded -> {
      final String value = loaded.get(key);
      if (value == null) {
        return Result.err(ConfigError.missing(key));
      }
      return parse.apply(value).mapErr(error -> ConfigError.invalid(key, value));
    });
  }

  private static <T> Result<T, ConfigError> orElse(
      final String key,
      final T fallback,
      final Function<String, Result<T, ConfigError>> parse) {
    return sources().flatMap(loaded -> {
      final String value = loaded.get(key);
      if (value == null) {
        return Result.ok(fallback);
      }
      return parse.apply(value).mapErr(error -> ConfigError.invalid(key, value));
    });
  }

  private static <T> Result<T, ConfigError> parse(
      final String value,
      final Function<String, T> parser) {
    try {
      return Result.ok(parser.apply(value.trim()));
    } catch (final RuntimeException exception) {
      return Result.err(ConfigError.of("Invalid value '" + value + "'"));
    }
  }

  private static Result<Sources, ConfigError> sources() {
    final Result<Sources, ConfigError> current = loaded;
    if (current != null) {
      return current;
    }

    synchronized (LOCK) {
      if (loaded == null) {
        loaded = Sources.load(loader(), args, System.getenv(), systemProperties());
      }
      return loaded;
    }
  }

  private static ClassLoader loader() {
    final ClassLoader context = Thread.currentThread().getContextClassLoader();
    return context == null ? Config.class.getClassLoader() : context;
  }

  private static Map<String, String> systemProperties() {
    final Properties properties = System.getProperties();
    final Map<String, String> system = new LinkedHashMap<>();
    for (final String name : properties.stringPropertyNames()) {
      system.put(name, properties.getProperty(name));
    }
    return system;
  }
}
