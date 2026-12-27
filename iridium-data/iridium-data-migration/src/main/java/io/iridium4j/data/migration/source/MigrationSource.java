package io.iridium4j.data.migration.source;

import io.iridium4j.core.result.Result;
import io.iridium4j.core.util.ClassLoaderUtils;
import io.iridium4j.core.util.StringUtils;
import io.iridium4j.data.migration.Migration;
import io.iridium4j.data.migration.MigrationException;
import io.iridium4j.data.migration.format.MigrationFormat;
import lombok.NonNull;

import java.io.InputStream;
import java.net.JarURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.stream.Stream;

/**
 * Loads {@link Migration}s in Iridium's format from a configured location.
 *
 * <p>Built-in sources cover in-memory lists ({@link #of(Migration...)}),
 * filesystem directories ({@link #directory(Path)}), and classpath locations
 * ({@link #classpath(String)}). Custom sources can be supplied as lambdas.
 */
@FunctionalInterface
public interface MigrationSource {

  /**
   * Loads all available migrations from this source.
   *
   * @return the loaded migrations, or an error if loading or parsing fails
   */
  Result<List<Migration>, Exception> load();

  /**
   * Creates an in-memory source from the given migrations.
   *
   * @param migrations the migrations to serve
   * @return a source returning an immutable copy of the given migrations
   */
  static MigrationSource of(final @NonNull Migration... migrations) {
    return of(List.of(migrations));
  }

  /**
   * Creates an in-memory source from the given list of migrations.
   *
   * @param migrations the migrations to serve
   * @return a source returning an immutable copy of the given migrations
   */
  static MigrationSource of(final @NonNull List<Migration> migrations) {
    final List<Migration> copy = List.copyOf(migrations);
    return () -> Result.ok(copy);
  }

  /**
   * Creates a source that scans a filesystem directory for Iridium-format
   * migration files ({@code <yyyy_MM_dd_NNN>__<description>.sql}).
   *
   * <p>Non-matching files and subdirectories are ignored.
   *
   * @param directory the directory to scan
   * @return a filesystem migration source
   */
  static MigrationSource directory(final @NonNull Path directory) {
    return () -> Result.of(() -> loadFromDirectory(directory));
  }

  /**
   * Creates a source that scans a classpath location for Iridium-format
   * migration files using the thread context class loader (falling back to
   * {@link MigrationSource}'s class loader).
   *
   * @param location the classpath directory (for example, {@code "db/migrations"})
   * @return a classpath migration source
   */
  static MigrationSource classpath(final @NonNull String location) {
    return classpath(location, ClassLoaderUtils.current(MigrationSource.class));
  }

  /**
   * Creates a source that scans a classpath location for Iridium-format
   * migration files using the specified class loader.
   *
   * @param location    the classpath directory (for example, {@code "db/migrations"})
   * @param classLoader the class loader to search
   * @return a classpath migration source
   */
  static MigrationSource classpath(
      final @NonNull String location,
      final @NonNull ClassLoader classLoader) {
    final String normalized = normalizeClasspathLocation(location);
    return () -> Result.of(() -> loadFromClasspath(normalized, classLoader));
  }

  private static List<Migration> loadFromDirectory(final Path directory) throws Exception {
    if (!Files.exists(directory)) {
      throw error("Migration directory does not exist: ", directory);
    }
    if (!Files.isDirectory(directory)) {
      throw error("Migration path is not a directory: ", directory);
    }

    final List<Migration> migrations = new ArrayList<>();
    try (Stream<Path> entries = Files.list(directory)) {
      final List<Path> files = entries
          .filter(Files::isRegularFile)
          .filter(path -> MigrationFormat.isMigrationFile(path.getFileName().toString()))
          .toList();

      for (final Path file : files) {
        final String content = Files.readString(file, StandardCharsets.UTF_8);
        migrations.add(parseOrThrow(file.getFileName().toString(), content));
      }
    }

    migrations.sort(Migration.byVersion());
    return List.copyOf(migrations);
  }

  private static List<Migration> loadFromClasspath(
    final String location,
    final ClassLoader classLoader
  ) throws Exception {
    final Enumeration<URL> directResources = classLoader.getResources(location);
    final Enumeration<URL> resources = directResources.hasMoreElements()
      ? directResources
      : classLoader.getResources(location + "/");
    if (!resources.hasMoreElements()) {
      throw error("Classpath migration location does not exist: ", location);
    }

    final List<Migration> migrations = new ArrayList<>();
    while (resources.hasMoreElements()) {
      final URL url = resources.nextElement();
      final List<Migration> chunk = switch (url.getProtocol()) {
        case "file" -> loadFromDirectory(Path.of(url.toURI()));
        case "jar" -> loadFromJar(url, location);
        default -> throw error("Unsupported classpath protocol '", url.getProtocol(), "' for ", url);
      };
      migrations.addAll(chunk);
    }

    migrations.sort(Migration.byVersion());
    return List.copyOf(migrations);
  }

  private static List<Migration> loadFromJar(
    final URL url,
    final String location
  ) throws Exception {
    final String prefix = location.endsWith("/") ? location : location + "/";
    final List<Migration> migrations = new ArrayList<>();
    final JarURLConnection connection = (JarURLConnection) url.openConnection();
    connection.setUseCaches(false);
    try (final JarFile jarFile = connection.getJarFile()) {
      final Enumeration<JarEntry> entries = jarFile.entries();
      while (entries.hasMoreElements()) {
        final JarEntry entry = entries.nextElement();
        final String name = entry.getName();
        if (entry.isDirectory() || !name.startsWith(prefix)) {
          continue;
        }
        final String relative = name.substring(prefix.length());
        if (relative.contains("/") || !MigrationFormat.isMigrationFile(relative)) {
          continue;
        }
        final String content;
        try (final InputStream stream = jarFile.getInputStream(entry)) {
          content = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
        migrations.add(parseOrThrow(relative, content));
      }
    }
    return List.copyOf(migrations);
  }

  private static Migration parseOrThrow(final String fileName, final String content) throws Exception {
    final Result<Migration, Exception> parsed = MigrationFormat.parse(fileName, content);
    if (parsed.isErr()) {
      throw parsed.unwrapErr();
    }
    return parsed.unwrap();
  }

  private static String normalizeClasspathLocation(final String location) {
    final String trimmed = StringUtils.trim(location.strip(), '/');
    if (trimmed.isEmpty()) {
      throw new IllegalArgumentException("location must not be blank");
    }
    return trimmed;
  }

  private static MigrationException error(final Object... parts) {
    final StringBuilder message = new StringBuilder();
    for (final Object part : parts) {
      message.append(part);
    }
    return new MigrationException(message.toString());
  }
}
