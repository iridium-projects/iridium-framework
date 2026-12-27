package io.iridium4j.config.source;

import io.iridium4j.config.ConfigError;
import io.iridium4j.core.result.Result;
import io.iridium4j.core.result.Unit;
import io.iridium4j.core.util.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Resolved configuration sources merged by precedence: command-line arguments,
 * environment variables, system properties and classpath files.
 *
 * <p>Lists are resolved as a whole from the highest-precedence tier (arguments,
 * environment, system properties, or individual profile/base file layer) that
 * defines the list key, preventing removed entries or fields from bleeding
 * through from lower-precedence sources.
 */
public final class Sources {

  private static final Pattern PROFILE = Pattern.compile("[A-Za-z0-9_-]+");

  private final SourceLayer arguments;
  private final SourceLayer system;
  private final List<SourceLayer> fileLayers;
  private final Map<String, String> environment;

  private Sources(
    final SourceLayer arguments,
    final SourceLayer system,
    final List<SourceLayer> fileLayers,
    final Map<String, String> environment
  ) {
    this.arguments = arguments;
    this.system = system;
    this.fileLayers = List.copyOf(fileLayers);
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
    return new Sources(arguments, SourceLayer.of(Map.of()), List.of(), Map.of());
  }

  /**
   * Loads and merges all configuration sources.
   *
   * @param loader           the class loader used to find configuration files
   * @param args             the command-line arguments
   * @param environment      the environment variables
   * @param systemProperties the system properties
   * @return the resolved sources, or an error
   */
  public static Result<Sources, ConfigError> load(
    final ClassLoader loader,
    final String[] args,
    final Map<String, String> environment,
    final Map<String, String> systemProperties
  ) {
    final SourceLayer arguments = SourceLayer.of(parseArgs(args == null ? new String[0] : args));
    final SourceLayer system = SourceLayer.of(systemProperties);
    final Map<String, String> env = environment == null ? Map.of() : environment;
    return profiles(arguments, system, env).flatMap(names -> {
      final List<SourceLayer> ascending = new ArrayList<>();
      Result<Unit, ConfigError> loaded = appendLayers(loader, "", ascending);
      for (final String profile : names) {
        loaded = loaded.flatMap(ignored -> appendLayers(loader, profile, ascending));
      }
      return loaded.map(ignored -> {
        Collections.reverse(ascending);
        return new Sources(arguments, system, ascending, env);
      });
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
    final Map<String, String> out
  ) {
    ConfigFiles.flatten(prefix, node, out);
  }

  /**
   * Returns the value for the key, using the highest-precedence source.
   *
   * <p>For indexed keys ({@code prefix[i]} or {@code prefix[i].field}), lookup
   * is confined to the highest-precedence tier that defines {@code prefix} so
   * entries from lower-precedence sources cannot bleed through.
   *
   * @param key the configuration key
   * @return the value, or {@code null} when the key is absent
   */
  public String get(final String key) {
    final String outer = this.outerListPrefix(key);
    if (outer != null) {
      final ListTier winner = this.winningListTier(outer);
      if (winner instanceof final ListTier.Layer layerWinner) {
        return layerWinner.layer().get(key);
      }
      if (winner instanceof ListTier.Env) {
        return this.fromEnvironment(key);
      }
      return null;
    }

    if (this.arguments.contains(key)) {
      return this.arguments.get(key);
    }

    final String env = this.fromEnvironment(key);
    if (env != null) {
      return env;
    }
    if (this.system.contains(key)) {
      return this.system.get(key);
    }
    for (final SourceLayer fileLayer : this.fileLayers) {
      if (fileLayer.contains(key)) {
        return fileLayer.get(key);
      }
    }
    return null;
  }

  /**
   * Returns whether the key is defined in any source.
   *
   * <p>For indexed keys ({@code prefix[i]} or {@code prefix[i].field}),
   * presence is checked strictly within the highest-precedence tier that
   * defines {@code prefix}.
   *
   * @param key the configuration key
   * @return {@code true} when the key has a value
   */
  public boolean has(final String key) {
    final String outer = this.outerListPrefix(key);
    if (outer != null) {
      final ListTier winner = this.winningListTier(outer);
      if (winner instanceof final ListTier.Layer layerWinner) {
        return layerWinner.layer().contains(key);
      }
      if (winner instanceof ListTier.Env) {
        return this.fromEnvironment(key) != null;
      }
      return false;
    }

    if (this.arguments.contains(key)
        || this.fromEnvironment(key) != null
        || this.system.contains(key)) {
      return true;
    }
    for (final SourceLayer fileLayer : this.fileLayers) {
      if (fileLayer.contains(key)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Returns whether any key under the prefix is defined.
   *
   * @param prefix the configuration key prefix
   * @return {@code true} when at least one key matches the prefix
   */
  public boolean present(final String prefix) {
    final String outer = this.outerListPrefix(prefix);
    if (outer != null) {
      final ListTier winner = this.winningListTier(outer);
      if (winner instanceof final ListTier.Layer layerWinner) {
        return this.anyKeyMatching(layerWinner.layer().keys(), key -> this.matchesPrefix(key, prefix));
      }
      return false;
    }

    if (this.anyStored(key -> this.matchesPrefix(key, prefix))) {
      return true;
    }

    final String envPrefix = Keys.separate(prefix).toUpperCase(Locale.ROOT);
    for (final String envKey : this.environment.keySet()) {
      if (envKey.equals(envPrefix) || envKey.startsWith(envPrefix + "_")) {
        return true;
      }
    }
    return false;
  }

  /**
   * Returns whether an indexed entry exists for the prefix in the
   * highest-precedence tier defining {@code prefix}.
   *
   * @param prefix the configuration key prefix
   * @param index  the zero-based index
   * @return {@code true} when the indexed entry is defined in the winning tier
   */
  public boolean hasIndex(
    final String prefix,
    final int index
  ) {
    final ListTier winner = this.winningListTier(prefix);
    return winner instanceof final ListTier.Layer layerWinner
      && layerWinner.layer().hasIndex(prefix, index);
  }

  /**
   * Returns the raw list elements from the highest-precedence tier defining
   * {@code key}, reading either consecutive indexed entries or a
   * comma-separated scalar from that tier alone.
   *
   * @param key the configuration list key
   * @return the raw list elements, or {@link Optional#empty()} when no tier defines {@code key}
   */
  public Optional<List<String>> rawList(final String key) {
    final ListTier winner = this.winningListTier(key);
    if (winner == null) {
      return Optional.empty();
    }
    if (winner instanceof final ListTier.Env envWinner) {
      return Optional.of(this.splitCsv(envWinner.value()));
    }

    final SourceLayer layer = ((ListTier.Layer) winner).layer();
    if (layer.hasIndex(key, 0)) {
      final List<String> items = new ArrayList<>();
      for (int i = 0; layer.hasIndex(key, i); i++) {
        final String item = layer.get(key + "[" + i + "]");
        if (item != null) {
          items.add(item);
        }
      }
      return Optional.of(List.copyOf(items));
    }

    return Optional.of(this.splitCsv(layer.get(key)));
  }

  /**
   * Returns the direct children of the prefix with their values.
   *
   * @param prefix the configuration key prefix
   * @return the child names mapped to their values
   */
  public Map<String, String> children(final String prefix) {
    final String outer = this.outerListPrefix(prefix);
    if (outer != null) {
      final ListTier winner = this.winningListTier(outer);
      if (!(winner instanceof final ListTier.Layer layerWinner)) {
        return Map.of();
      }
      final SourceLayer layer = layerWinner.layer();
      final Map<String, String> result = new LinkedHashMap<>();
      for (final String key : layer.keys()) {
        final String child = this.leafChild(key, prefix);
        if (child != null) {
          result.putIfAbsent(child, layer.get(Keys.join(prefix, child)));
        }
      }
      return result;
    }

    final Map<String, String> result = new LinkedHashMap<>();
    for (final String key : this.storedKeys()) {
      final String child = this.leafChild(key, prefix);
      if (child != null) {
        result.putIfAbsent(child, this.get(Keys.join(prefix, child)));
      }
    }

    final String envPrefix = prefix.isEmpty()
      ? ""
      : Keys.separate(prefix).toUpperCase(Locale.ROOT) + "_";
    for (final String envKey : this.environment.keySet()) {
      if (!prefix.isEmpty() && !envKey.startsWith(envPrefix)) {
        continue;
      }

      final String remainder = prefix.isEmpty() ? envKey : envKey.substring(envPrefix.length());
      if (remainder.isEmpty() || remainder.contains("_")) {
        continue;
      }
      final String child = remainder.toLowerCase(Locale.ROOT);
      result.putIfAbsent(child, this.get(Keys.join(prefix, child)));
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
    final String outer = this.outerListPrefix(prefix);
    if (outer != null) {
      final ListTier winner = this.winningListTier(outer);
      if (!(winner instanceof final ListTier.Layer layerWinner)) {
        return Map.of();
      }
      final SourceLayer layer = layerWinner.layer();
      final Map<String, String> result = new LinkedHashMap<>();
      for (final String key : layer.keys()) {
        final String remainder = this.remainder(key, prefix);
        if (remainder != null && !remainder.isEmpty() && remainder.indexOf('[') < 0) {
          result.putIfAbsent(remainder, layer.get(Keys.join(prefix, remainder)));
        }
      }
      return result;
    }

    final Map<String, String> result = new LinkedHashMap<>();
    for (final String key : this.storedKeys()) {
      final String remainder = this.remainder(key, prefix);
      if (remainder != null && !remainder.isEmpty() && remainder.indexOf('[') < 0) {
        result.putIfAbsent(remainder, this.get(Keys.join(prefix, remainder)));
      }
    }

    final String envPrefix = prefix.isEmpty()
      ? ""
      : Keys.separate(prefix).toUpperCase(Locale.ROOT) + "_";
    for (final String envKey : this.environment.keySet()) {
      if (!prefix.isEmpty() && !envKey.startsWith(envPrefix)) {
        continue;
      }

      final String remainder = prefix.isEmpty() ? envKey : envKey.substring(envPrefix.length());
      if (remainder.isEmpty() || remainder.contains("_")) {
        continue;
      }
      final String child = remainder.toLowerCase(Locale.ROOT);
      result.putIfAbsent(child, this.get(Keys.join(prefix, child)));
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
    final Set<String> keys = new LinkedHashSet<>();
    for (int i = this.fileLayers.size() - 1; i >= 0; i--) {
      keys.addAll(this.fileLayers.get(i).keys());
    }
    return Set.copyOf(keys);
  }

  private ListTier winningListTier(final String prefix) {
    final String outer = this.outerListPrefix(prefix);
    if (outer != null) {
      final ListTier outerWinner = this.winningListTier(outer);
      if (outerWinner instanceof final ListTier.Layer layerWinner
          && layerWinner.layer().definesList(prefix)) {
        return outerWinner;
      }
      return null;
    }

    if (this.arguments.definesList(prefix)) {
      return new ListTier.Layer(this.arguments);
    }

    final String env = this.fromEnvironment(prefix);
    if (env != null) {
      return new ListTier.Env(env);
    }

    if (this.system.definesList(prefix)) {
      return new ListTier.Layer(this.system);
    }

    for (final SourceLayer fileLayer : this.fileLayers) {
      if (fileLayer.definesList(prefix)) {
        return new ListTier.Layer(fileLayer);
      }
    }
    return null;
  }

  private String outerListPrefix(final String key) {
    final int open = key.indexOf('[');
    if (open <= 0) {
      return null;
    }

    final int close = key.indexOf(']', open + 1);
    if (close <= open + 1) {
      return null;
    }

    for (int i = open + 1; i < close; i++) {
      final char ch = key.charAt(i);
      if (ch < '0' || ch > '9') {
        return null;
      }
    }

    final int next = close + 1;
    if (next < key.length()) {
      final char after = key.charAt(next);
      if (after != '.' && after != '[') {
        return null;
      }
    }

    return key.substring(0, open);
  }

  private List<String> splitCsv(final String raw) {
    if (raw == null || raw.isEmpty()) {
      return List.of();
    }
    return StringUtils.split(raw, ',');
  }

  private String fromEnvironment(final String key) {
    for (final String candidate : Keys.envCandidates(key)) {
      if (this.environment.containsKey(candidate)) {
        return this.environment.get(candidate);
      }
    }
    return null;
  }

  private boolean anyStored(final Predicate<String> predicate) {
    return this.anyKeyMatching(this.storedKeys(), predicate);
  }

  private boolean anyKeyMatching(final Set<String> keys, final Predicate<String> predicate) {
    for (final String key : keys) {
      if (predicate.test(key)) {
        return true;
      }
    }
    return false;
  }

  private Set<String> storedKeys() {
    final Set<String> keys = new LinkedHashSet<>();
    for (int i = this.fileLayers.size() - 1; i >= 0; i--) {
      keys.addAll(this.fileLayers.get(i).keys());
    }
    keys.addAll(this.system.keys());
    keys.addAll(this.arguments.keys());
    return keys;
  }

  private String leafChild(
    final String key,
    final String prefix
  ) {
    final String remainder = this.remainder(key, prefix);
    if (remainder == null || remainder.isEmpty() || remainder.indexOf('.') >= 0 || remainder.indexOf('[') >= 0) {
      return null;
    }
    return remainder;
  }

  private String remainder(
    final String key,
    final String prefix
  ) {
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

  private boolean matchesPrefix(
    final String key,
    final String prefix
  ) {
    if (key.equals(prefix) || key.startsWith(prefix + ".") || key.startsWith(prefix + "[")) {
      return true;
    }

    final String canonKey = Keys.canonical(key);
    final String canonPrefix = Keys.canonical(prefix);
    return canonKey.equals(canonPrefix)
      || canonKey.startsWith(canonPrefix + ".")
      || canonKey.startsWith(canonPrefix + "[");
  }

  private static Result<Unit, ConfigError> appendLayers(
    final ClassLoader loader,
    final String profile,
    final List<SourceLayer> out
  ) {
    return ConfigFiles.loadLayers(loader, profile).map(layers -> {
      out.addAll(layers);
      return Unit.INSTANCE;
    });
  }

  private static Result<List<String>, ConfigError> profiles(
    final SourceLayer arguments,
    final SourceLayer system,
    final Map<String, String> environment
  ) {
    final String raw = StringUtils.firstNonBlank(
      arguments.get("iridium.profiles"),
      system.get("iridium.profiles"),
      environment.get("IRIDIUM_PROFILES")
    );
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

  private sealed interface ListTier {
    record Layer(SourceLayer layer) implements ListTier {
    }

    record Env(String value) implements ListTier {
    }
  }
}
