package io.iridium4j.config.source;

import io.iridium4j.config.ConfigError;

import io.iridium4j.core.result.Result;
import io.iridium4j.core.result.Unit;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/**
 * Loads configuration from {@code application.properties} and YAML files on the
 * classpath, including profile-specific variants.
 */
public final class ConfigFiles {

  private ConfigFiles() {
  }

  /**
   * Loads {@code application.properties}, {@code application.yaml}, and
   * {@code application.yml} (or their profile-suffixed variants) from the
   * classpath into {@code files}.
   *
   * @param loader  the class loader used to locate configuration resources
   * @param files   the target layer receiving loaded key/value pairs
   * @param profile the profile suffix, or an empty string for base files
   * @return success, or a configuration error if any file cannot be read or parsed
   */
  static Result<Unit, ConfigError> load(
      final ClassLoader loader,
      final SourceLayer files,
      final String profile) {
    final String suffix = profile.isEmpty() ? "" : "-" + profile;
    return loadProperties(loader, files, "application" + suffix + ".properties")
        .flatMap(ignored -> loadYaml(loader, files, "application" + suffix + ".yaml"))
        .flatMap(ignored -> loadYaml(loader, files, "application" + suffix + ".yml"));
  }

  /**
   * Loads {@code application.properties}, {@code application.yaml}, and
   * {@code application.yml} (or their profile-suffixed variants) from the
   * classpath as separate {@link SourceLayer} instances in ascending precedence
   * order.
   *
   * @param loader  the class loader used to locate configuration resources
   * @param profile the profile suffix, or an empty string for base files
   * @return loaded non-empty layers in ascending precedence order, or an error
   */
  static Result<List<SourceLayer>, ConfigError> loadLayers(
    final ClassLoader loader,
    final String profile
  ) {
    final String suffix = profile.isEmpty() ? "" : "-" + profile;
    final List<SourceLayer> layers = new ArrayList<>();

    return loadPropertiesLayer(loader, "application" + suffix + ".properties", layers)
      .flatMap(ignored -> loadYamlLayer(loader, "application" + suffix + ".yaml", layers))
      .flatMap(ignored -> loadYamlLayer(loader, "application" + suffix + ".yml", layers))
      .map(ignored -> List.copyOf(layers));
  }

  /**
   * Recursively flattens a parsed YAML structure of maps, lists, and scalar
   * values into dotted and indexed key/value entries.
   *
   * @param prefix the accumulated key prefix
   * @param node   the current YAML node (map, list, or scalar)
   * @param out    the output map populated with flattened entries
   */
  static void flatten(
    final String prefix,
    final Object node,
    final Map<String, String> out
  ) {
    if (node instanceof final Map<?, ?> map) {
      for (final Map.Entry<?, ?> entry : map.entrySet()) {
        flatten(Keys.join(prefix, String.valueOf(entry.getKey())), entry.getValue(), out);
      }
      return;
    }

    if (node instanceof final List<?> list) {
      if (list.isEmpty()) {
        if (!prefix.isEmpty()) {
          out.put(prefix, "");
        }
        return;
      }
      for (int i = 0; i < list.size(); i++) {
        flatten(prefix + "[" + i + "]", list.get(i), out);
      }
      return;
    }

    if (node != null && !prefix.isEmpty()) {
      out.put(prefix, String.valueOf(node));
    }
  }

  private static Result<Unit, ConfigError> loadPropertiesLayer(
    final ClassLoader loader,
    final String name,
    final List<SourceLayer> layers
  ) {
    final SourceLayer layer = new SourceLayer();
    return loadProperties(loader, layer, name).map(ignored -> {
      if (!layer.isEmpty()) {
        layers.add(layer);
      }
      return Unit.INSTANCE;
    });
  }

  private static Result<Unit, ConfigError> loadYamlLayer(
    final ClassLoader loader,
    final String name,
    final List<SourceLayer> layers
  ) {
    final SourceLayer layer = new SourceLayer();
    return loadYaml(loader, layer, name).map(ignored -> {
      if (!layer.isEmpty()) {
        layers.add(layer);
      }
      return Unit.INSTANCE;
    });
  }

  private static Result<Unit, ConfigError> loadProperties(
      final ClassLoader loader,
      final SourceLayer files,
      final String name) {
    final URL url = loader.getResource(name);
    if (url == null) {
      return Result.ok(Unit.INSTANCE);
    }

    try (InputStream in = url.openStream();
        Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
      final Properties properties = new Properties();
      properties.load(reader);
      for (final String key : properties.stringPropertyNames()) {
        files.put(key, properties.getProperty(key));
      }
      return Result.ok(Unit.INSTANCE);
    } catch (final IOException exception) {
      return Result.err(ConfigError.of("Failed to read " + name));
    }
  }

  private static Result<Unit, ConfigError> loadYaml(
      final ClassLoader loader,
      final SourceLayer files,
      final String name) {
    final URL url = loader.getResource(name);
    if (url == null) {
      return Result.ok(Unit.INSTANCE);
    }

    try (InputStream in = url.openStream();
        Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
      final Object document = new Yaml(new SafeConstructor(new LoaderOptions())).load(reader);
      if (document == null) {
        return Result.ok(Unit.INSTANCE);
      }
      if (!(document instanceof Map<?, ?>)) {
        return Result.err(ConfigError.of(name + " must be a mapping"));
      }

      final Map<String, String> flat = new LinkedHashMap<>();
      flatten("", document, flat);
      flat.forEach(files::put);
      return Result.ok(Unit.INSTANCE);
    } catch (final RuntimeException | IOException exception) {
      return Result.err(ConfigError.of("Failed to read " + name));
    }
  }
}
