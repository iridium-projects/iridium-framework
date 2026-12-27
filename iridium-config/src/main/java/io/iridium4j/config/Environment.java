package io.iridium4j.config;

import io.iridium4j.config.source.Sources;
import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.result.Result;
import io.iridium4j.core.util.ClassLoaderUtils;
import io.iridium4j.core.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;
import java.util.function.Function;

/**
 * Immutable, instance-backed configuration reader scoped to an
 * {@link io.iridium4j.core.context.ApplicationContext} (or constructed directly
 * for unit tests).
 *
 * <p>Unlike the static {@link Config} facade, each {@code Environment} holds
 * its own resolved {@link Sources} so multiple application contexts can coexist
 * concurrently in the same JVM with independent properties and profiles.
 */
public final class Environment {

  private final Result<Sources, ConfigError> loaded;

  private Environment(final Result<Sources, ConfigError> loaded) {
    this.loaded = Objects.requireNonNull(loaded, "loaded must not be null");
  }

  /**
   * Loads an {@link Environment} from classpath files, system properties,
   * environment variables, command-line arguments, and highest-precedence
   * overrides.
   *
   * @param loader    class loader used to locate {@code application.*} files
   * @param args      raw command-line arguments
   * @param overrides highest-precedence property overrides (including {@code iridium.profiles})
   * @return a newly loaded environment
   */
  public static Environment load(
      final ClassLoader loader,
      final String[] args,
      final Map<String, String> overrides
  ) {
    final ClassLoader effectiveLoader = loader != null ? loader : ClassLoaderUtils.current(Environment.class);
    final String[] effectiveArgs = combineArgs(args, overrides);
    return new Environment(Sources.load(effectiveLoader, effectiveArgs, System.getenv(), systemProperties()));
  }

  /**
   * Loads an {@link Environment} using the current thread context class loader
   * and the supplied command-line arguments.
   *
   * @param args raw command-line arguments
   * @return a newly loaded environment
   */
  public static Environment load(final String... args) {
    return load(ClassLoaderUtils.current(Environment.class), args, Map.of());
  }

  /**
   * Creates an in-memory {@link Environment} backed solely by {@code values},
   * ignoring classpath files, environment variables, and system properties.
   *
   * @param values key/value configuration entries
   * @return an in-memory environment
   */
  public static Environment of(final Map<String, String> values) {
    return new Environment(Result.ok(Sources.of(values == null ? Map.of() : values)));
  }

  /**
   * Resolves the {@link Environment} registered in {@code pool}, falling back
   * to the process-wide {@link Config#environment()} when {@code pool} is
   * {@code null} or contains no scoped {@link Environment} bean.
   *
   * @param pool the active bean pool, or {@code null}
   * @return the resolved environment
   */
  public static Environment resolve(final BeanPool pool) {
    if (pool != null) {
      final Optional<Environment> scoped = pool.find(Environment.class);
      if (scoped.isPresent()) {
        return scoped.get();
      }
    }
    return Config.environment();
  }

  /**
   * Creates an {@link Environment} from an already-loaded {@link Sources}
   * result.
   *
   * @param sources the loaded sources or configuration error
   * @return an environment backed by {@code sources}
   */
  static Environment fromSources(final Result<Sources, ConfigError> sources) {
    return new Environment(sources);
  }

  /**
   * Returns whether a value is defined for the key.
   *
   * @param key the configuration key
   * @return {@code true} when the key has a value
   */
  public boolean has(final String key) {
    return this.loaded.isOk() && this.loaded.unwrap().has(key);
  }

  /**
   * Returns whether any key under the prefix is defined.
   *
   * @param prefix the configuration key prefix
   * @return {@code true} when at least one key matches the prefix
   */
  public boolean present(final String prefix) {
    return this.loaded.isOk() && this.loaded.unwrap().present(prefix);
  }

  /**
   * Returns the raw string value for the key.
   *
   * @param key the configuration key
   * @return the value, or {@code null} when the key is absent
   */
  public String find(final String key) {
    return this.loaded.isOk() ? this.loaded.unwrap().get(key) : null;
  }

  /**
   * Reads a required string value.
   *
   * @param key the configuration key
   * @return the value, or a missing-key error
   */
  public Result<String, ConfigError> string(final String key) {
    return this.required(key, Result::ok);
  }

  /**
   * Reads a string value, falling back when the key is absent.
   *
   * @param key      the configuration key
   * @param fallback the value used when the key is absent
   * @return the configured or fallback value
   */
  public Result<String, ConfigError> string(final String key, final String fallback) {
    return this.orElse(key, fallback, Result::ok);
  }

  /**
   * Reads a required integer value.
   *
   * @param key the configuration key
   * @return the parsed value, or an error
   */
  public Result<Integer, ConfigError> integer(final String key) {
    return this.required(key, Config::parseInt);
  }

  /**
   * Reads an integer value, falling back when the key is absent.
   *
   * @param key      the configuration key
   * @param fallback the value used when the key is absent
   * @return the parsed or fallback value
   */
  public Result<Integer, ConfigError> integer(final String key, final int fallback) {
    return this.orElse(key, fallback, Config::parseInt);
  }

  /**
   * Reads a required {@code long} value.
   *
   * @param key the configuration key
   * @return the parsed value, or an error
   */
  public Result<Long, ConfigError> longValue(final String key) {
    return this.required(key, Config::parseLong);
  }

  /**
   * Reads a {@code long} value, falling back when the key is absent.
   *
   * @param key      the configuration key
   * @param fallback the value used when the key is absent
   * @return the parsed or fallback value
   */
  public Result<Long, ConfigError> longValue(final String key, final long fallback) {
    return this.orElse(key, fallback, Config::parseLong);
  }

  /**
   * Reads a required {@code double} value.
   *
   * @param key the configuration key
   * @return the parsed value, or an error
   */
  public Result<Double, ConfigError> doubleValue(final String key) {
    return this.required(key, Config::parseDouble);
  }

  /**
   * Reads a {@code double} value, falling back when the key is absent.
   *
   * @param key      the configuration key
   * @param fallback the value used when the key is absent
   * @return the parsed or fallback value
   */
  public Result<Double, ConfigError> doubleValue(final String key, final double fallback) {
    return this.orElse(key, fallback, Config::parseDouble);
  }

  /**
   * Reads a required {@code float} value.
   *
   * @param key the configuration key
   * @return the parsed value, or an error
   */
  public Result<Float, ConfigError> floatValue(final String key) {
    return this.required(key, Config::parseFloat);
  }

  /**
   * Reads a {@code float} value, falling back when the key is absent.
   *
   * @param key      the configuration key
   * @param fallback the value used when the key is absent
   * @return the parsed or fallback value
   */
  public Result<Float, ConfigError> floatValue(final String key, final float fallback) {
    return this.orElse(key, fallback, Config::parseFloat);
  }

  /**
   * Reads a required {@code short} value.
   *
   * @param key the configuration key
   * @return the parsed value, or an error
   */
  public Result<Short, ConfigError> shortValue(final String key) {
    return this.required(key, Config::parseShort);
  }

  /**
   * Reads a {@code short} value, falling back when the key is absent.
   *
   * @param key      the configuration key
   * @param fallback the value used when the key is absent
   * @return the parsed or fallback value
   */
  public Result<Short, ConfigError> shortValue(final String key, final short fallback) {
    return this.orElse(key, fallback, Config::parseShort);
  }

  /**
   * Reads a required {@code byte} value.
   *
   * @param key the configuration key
   * @return the parsed value, or an error
   */
  public Result<Byte, ConfigError> byteValue(final String key) {
    return this.required(key, Config::parseByte);
  }

  /**
   * Reads a {@code byte} value, falling back when the key is absent.
   *
   * @param key      the configuration key
   * @param fallback the value used when the key is absent
   * @return the parsed or fallback value
   */
  public Result<Byte, ConfigError> byteValue(final String key, final byte fallback) {
    return this.orElse(key, fallback, Config::parseByte);
  }

  /**
   * Reads a required boolean value.
   *
   * @param key the configuration key
   * @return the parsed value, or an error
   */
  public Result<Boolean, ConfigError> bool(final String key) {
    return this.required(key, Config::parseBool);
  }

  /**
   * Reads a boolean value, falling back when the key is absent.
   *
   * @param key      the configuration key
   * @param fallback the value used when the key is absent
   * @return the parsed or fallback value
   */
  public Result<Boolean, ConfigError> bool(final String key, final boolean fallback) {
    return this.orElse(key, fallback, Config::parseBool);
  }

  /**
   * Reads a required enum value.
   *
   * @param key  the configuration key
   * @param type the enum type
   * @param <E>  the enum type
   * @return the parsed constant, or an error
   */
  public <E extends Enum<E>> Result<E, ConfigError> enumeration(
      final String key,
      final Class<E> type
  ) {
    return this.required(key, value -> Config.parseEnum(value, type));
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
  public <E extends Enum<E>> Result<E, ConfigError> enumeration(
      final String key,
      final Class<E> type,
      final E fallback
  ) {
    return this.orElse(key, fallback, value -> Config.parseEnum(value, type));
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
  public <T> Result<List<T>, ConfigError> list(
      final String key,
      final Function<String, Result<T, ConfigError>> convert
  ) {
    return this.loaded.flatMap(sources -> readList(sources, key, convert));
  }

  /**
   * Reads a list built from consecutive indexed entries using a factory.
   *
   * @param prefix  the configuration key prefix
   * @param factory creates an item for each index
   * @param <T>     the item type
   * @return the list, or an error
   */
  public <T> Result<List<T>, ConfigError> indexed(
      final String prefix,
      final Function<Integer, Result<T, ConfigError>> factory
  ) {
    return this.loaded.flatMap(sources -> {
      final List<Result<T, ConfigError>> items = new ArrayList<>();
      for (int i = 0; sources.hasIndex(prefix, i); i++) {
        items.add(factory.apply(i));
      }
      return sequence(items);
    });
  }

  /**
   * Reads a map from the direct children of a prefix.
   *
   * @param prefix  the configuration key prefix
   * @param convert converts each raw child value
   * @param <T>     the value type
   * @return the map, or an error
   */
  public <T> Result<Map<String, T>, ConfigError> map(
      final String prefix,
      final Function<String, Result<T, ConfigError>> convert
  ) {
    return this.loaded.flatMap(sources -> {
      final Map<String, T> result = new LinkedHashMap<>();
      for (final Map.Entry<String, String> entry : sources.entries(prefix).entrySet()) {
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
  public <T> Result<T, ConfigError> missing(final String key) {
    return Result.err(ConfigError.missing(key));
  }

  private <T> Result<T, ConfigError> required(
      final String key,
      final Function<String, Result<T, ConfigError>> parse
  ) {
    return this.loaded.flatMap(sources -> {
      final String value = sources.get(key);
      if (value == null) {
        return Result.err(ConfigError.missing(key));
      }
      return parse.apply(value).mapErr(error -> ConfigError.invalid(key, value));
    });
  }

  private <T> Result<T, ConfigError> orElse(
      final String key,
      final T fallback,
      final Function<String, Result<T, ConfigError>> parse
  ) {
    return this.loaded.flatMap(sources -> {
      final String value = sources.get(key);
      if (value == null) {
        return Result.ok(fallback);
      }
      return parse.apply(value).mapErr(error -> ConfigError.invalid(key, value));
    });
  }

  private static <T> Result<List<T>, ConfigError> readList(
      final Sources sources,
      final String key,
      final Function<String, Result<T, ConfigError>> convert
  ) {
    if (sources.hasIndex(key, 0)) {
      final List<Result<T, ConfigError>> indexed = new ArrayList<>();
      for (int i = 0; sources.hasIndex(key, i); i++) {
        final String indexedKey = key + "[" + i + "]";
        final String raw = sources.get(indexedKey);
        indexed.add(raw == null
            ? Result.err(ConfigError.missing(indexedKey))
            : convert.apply(raw).mapErr(error -> ConfigError.invalid(indexedKey, raw)));
      }
      return sequence(indexed);
    }

    final String raw = sources.get(key);
    if (raw == null || raw.isEmpty()) {
      return Result.ok(List.of());
    }

    final List<Result<T, ConfigError>> items = new ArrayList<>();
    for (final String trimmed : StringUtils.split(raw, ',')) {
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

  private static String[] combineArgs(final String[] args, final Map<String, String> overrides) {
    final String[] base = args == null ? new String[0] : args;
    if (overrides == null || overrides.isEmpty()) {
      return base;
    }

    final List<String> combined = new ArrayList<>(base.length + overrides.size());
    for (final String arg : base) {
      combined.add(arg);
    }
    for (final Map.Entry<String, String> entry : overrides.entrySet()) {
      combined.add("--" + entry.getKey() + "=" + entry.getValue());
    }
    return combined.toArray(new String[0]);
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
