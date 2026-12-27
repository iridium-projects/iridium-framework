package io.iridium4j.config.source;

import io.iridium4j.config.ConfigError;

import io.iridium4j.core.result.Result;
import io.iridium4j.core.result.Unit;
import io.iridium4j.core.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Resolved configuration sources merged by precedence: command-line arguments,
 * environment variables, system properties and classpath files.
 */
public final class Sources {

  private static final Pattern PROFILE = Pattern.compile("[A-Za-z0-9_-]+");

  private final SourceLayer arguments;
  private final SourceLayer system;
  private final SourceLayer files;
  private final Map<String, String> environment;

  private Sources(
      final SourceLayer arguments,
      final SourceLayer system,
      final SourceLayer files,
      final Map<String, String> environment) {
    this.arguments = arguments;
    this.system = system;
    this.files = files;
    this.environment = environment;
  }

  /**
   * Creates configuration sources backed exclusively by an in-memory map of
   * key/value pairs (no classpath files, environment variables, or system
   * properties). Primarily intended for isolated unit tests.
   *
   * @param values the configuration key/value pairs
   * @return resolved sources containing only {@code values}
   */
  public static Sources of(final Map<String, String> values) {
    final SourceLayer arguments = SourceLayer.of(values == null ? Map.of() : values);
    return new Sources(arguments, SourceLayer.of(Map.of()), new SourceLayer(), Map.of());
  }

  /**
   * Loads and merges all configuration sources.
   *
   * @param loader the class loader used to find configuration files
   * @param args the command-line arguments
   * @param environment the environment variables
   * @param systemProperties the system properties
   * @return the resolved sources, or an error
   */
  public static Result<Sources, ConfigError> load(
      final ClassLoader loader,
      final String[] args,
      final Map<String, String> environment,
      final Map<String, String> systemProperties) {
    final SourceLayer arguments = SourceLayer.of(parseArgs(args == null ? new String[0] : args));
    final SourceLayer system = SourceLayer.of(systemProperties);
    final Map<String, String> env = environment == null ? Map.of() : environment;
    return profiles(arguments, system, env).flatMap(names -> {
      final SourceLayer files = new SourceLayer();
      Result<Unit, ConfigError> loaded = ConfigFiles.load(loader, files, "");
      for (final String profile : names) {
        loaded = loaded.flatMap(ignored -> ConfigFiles.load(loader, files, profile));
      }
      return loaded.map(ignored -> new Sources(arguments, system, files, env));
    });
  }

  /**
   * Flattens a parsed nested configuration node into dotted and indexed
   * key/value entries.
   *
   * @param prefix the accumulated key prefix
   * @param node   the current configuration node (map, list, or scalar)
   * @param out    the output map populated with flattened entries
   */
  static void flatten(
      final String prefix,
      final Object node,
      final Map<String, String> out) {
    ConfigFiles.flatten(prefix, node, out);
  }

  /**
   * Returns the value for the key, using the highest-precedence source.
   *
   * @param key the configuration key
   * @return the value, or {@code null} when the key is absent
   */
  public String get(final String key) {
    if (arguments.contains(key)) {
      return arguments.get(key);
    }

    final String env = fromEnvironment(key);
    if (env != null) {
      return env;
    }
    if (system.contains(key)) {
      return system.get(key);
    }
    return files.get(key);
  }

  /**
   * Returns whether the key is defined in any source.
   *
   * @param key the configuration key
   * @return {@code true} when the key has a value
   */
  public boolean has(final String key) {
    return arguments.contains(key)
        || fromEnvironment(key) != null
        || system.contains(key)
        || files.contains(key);
  }

  /**
   * Returns whether any key under the prefix is defined.
   *
   * @param prefix the configuration key prefix
   * @return {@code true} when at least one key matches the prefix
   */
  public boolean present(final String prefix) {
    if (anyStored(key -> matchesPrefix(key, prefix))) {
      return true;
    }

    final String envPrefix = Keys.separate(prefix).toUpperCase(Locale.ROOT);
    for (final String envKey : environment.keySet()) {
      if (envKey.equals(envPrefix) || envKey.startsWith(envPrefix + "_")) {
        return true;
      }
    }
    return false;
  }

  /**
   * Returns whether an indexed entry exists for the prefix.
   *
   * @param prefix the configuration key prefix
   * @param index the zero-based index
   * @return {@code true} when the indexed entry is defined
   */
  public boolean hasIndex(
      final String prefix,
      final int index) {
    final String token = prefix + "[" + index + "]";
    final String canonical = Keys.canonical(token);
    return anyStored(key -> key.equals(token)
        || key.startsWith(token + ".")
        || key.startsWith(token + "[")
        || Keys.canonical(key).equals(canonical)
        || Keys.canonical(key).startsWith(canonical + ".")
        || Keys.canonical(key).startsWith(canonical + "["));
  }

  /**
   * Returns the direct children of the prefix with their values.
   *
   * @param prefix the configuration key prefix
   * @return the child names mapped to their values
   */
  public Map<String, String> children(final String prefix) {
    final Map<String, String> result = new LinkedHashMap<>();
    for (final String key : storedKeys()) {
      final String child = leafChild(key, prefix);
      if (child != null) {
        result.putIfAbsent(child, get(Keys.join(prefix, child)));
      }
    }

    final String envPrefix = prefix.isEmpty()
        ? ""
        : Keys.separate(prefix).toUpperCase(Locale.ROOT) + "_";
    for (final String envKey : environment.keySet()) {
      if (!prefix.isEmpty() && !envKey.startsWith(envPrefix)) {
        continue;
      }

      final String remainder = prefix.isEmpty() ? envKey : envKey.substring(envPrefix.length());
      if (remainder.isEmpty() || remainder.contains("_")) {
        continue;
      }
      final String child = remainder.toLowerCase(Locale.ROOT);
      result.putIfAbsent(child, get(Keys.join(prefix, child)));
    }
    return result;
  }

  /**
   * Returns all map entries under the prefix, including nested dotted keys
   * (excluding indexed list entries) as well as direct environment children.
   *
   * @param prefix the configuration key prefix
   * @return relative keys mapped to their highest-precedence values
   */
  public Map<String, String> entries(final String prefix) {
    final Map<String, String> result = new LinkedHashMap<>();
    for (final String key : storedKeys()) {
      final String remainder = remainder(key, prefix);
      if (remainder != null && !remainder.isEmpty() && remainder.indexOf('[') < 0) {
        result.putIfAbsent(remainder, get(Keys.join(prefix, remainder)));
      }
    }

    final String envPrefix = prefix.isEmpty()
        ? ""
        : Keys.separate(prefix).toUpperCase(Locale.ROOT) + "_";
    for (final String envKey : environment.keySet()) {
      if (!prefix.isEmpty() && !envKey.startsWith(envPrefix)) {
        continue;
      }

      final String remainder = prefix.isEmpty() ? envKey : envKey.substring(envPrefix.length());
      if (remainder.isEmpty() || remainder.contains("_")) {
        continue;
      }
      final String child = remainder.toLowerCase(Locale.ROOT);
      result.putIfAbsent(child, get(Keys.join(prefix, child)));
    }
    return result;
  }

  /**
   * Returns all raw keys loaded from classpath configuration files
   * ({@code application.properties}, {@code application.yaml}, {@code application.yml},
   * and profile-specific variants), excluding environment variables, system
   * properties, and command-line arguments.
   *
   * @return immutable set of file-loaded configuration keys
   */
  public Set<String> fileKeys() {
    return Set.copyOf(files.keys());
  }

  private String fromEnvironment(final String key) {
    for (final String candidate : Keys.envCandidates(key)) {
      if (environment.containsKey(candidate)) {
        return environment.get(candidate);
      }
    }
    return null;
  }

  private boolean anyStored(final Predicate<String> predicate) {
    for (final String key : storedKeys()) {
      if (predicate.test(key)) {
        return true;
      }
    }
    return false;
  }

  private Set<String> storedKeys() {
    final Set<String> keys = new LinkedHashSet<>();
    keys.addAll(files.keys());
    keys.addAll(system.keys());
    keys.addAll(arguments.keys());
    return keys;
  }

  private static String leafChild(
      final String key,
      final String prefix) {
    final String remainder = remainder(key, prefix);
    if (remainder == null || remainder.isEmpty() || remainder.indexOf('.') >= 0 || remainder.indexOf('[') >= 0) {
      return null;
    }
    return remainder;
  }

  private static String remainder(
      final String key,
      final String prefix) {
    if (prefix.isEmpty()) {
      return key;
    }
    if (key.startsWith(prefix + ".")) {
      return key.substring(prefix.length() + 1);
    }

    final String canonicalPrefix = Keys.canonical(prefix) + ".";
    final String canonicalKey = Keys.canonical(key);
    if (canonicalKey.startsWith(canonicalPrefix)) {
      return canonicalKey.substring(canonicalPrefix.length());
    }
    return null;
  }

  private static boolean matchesPrefix(
      final String key,
      final String prefix) {
    if (key.equals(prefix) || key.startsWith(prefix + ".") || key.startsWith(prefix + "[")) {
      return true;
    }

    final String canonKey = Keys.canonical(key);
    final String canonPrefix = Keys.canonical(prefix);
    return canonKey.equals(canonPrefix)
        || canonKey.startsWith(canonPrefix + ".")
        || canonKey.startsWith(canonPrefix + "[");
  }

  private static Result<List<String>, ConfigError> profiles(
      final SourceLayer arguments,
      final SourceLayer system,
      final Map<String, String> environment) {
    final String raw = StringUtils.firstNonBlank(
        arguments.get("iridium.profiles"),
        system.get("iridium.profiles"),
        environment.get("IRIDIUM_PROFILES"));
    if (raw == null) {
      return Result.ok(List.of());
    }

    final List<String> names = new ArrayList<>();
    for (final String name : StringUtils.split(raw, ',')) {
      if (!PROFILE.matcher(name).matches()) {
        return Result.err(ConfigError.of("Invalid configuration profile '" + name + "'"));
      }
      names.add(name);
    }
    return Result.ok(names);
  }

  private static Map<String, String> parseArgs(final String[] args) {
    final Map<String, String> result = new LinkedHashMap<>();
    for (int i = 0; i < args.length; i++) {
      final String arg = args[i];
      if (arg == null || !arg.startsWith("--") || arg.length() == 2) {
        continue;
      }

      final String body = arg.substring(2);
      final int eq = body.indexOf('=');
      if (eq >= 0) {
        result.put(body.substring(0, eq), body.substring(eq + 1));
        continue;
      }
      if (i + 1 < args.length && args[i + 1] != null && !args[i + 1].startsWith("--")) {
        result.put(body, args[++i]);
        continue;
      }
      result.put(body, "true");
    }
    return result;
  }
}
