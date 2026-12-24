package cc.asylum.iridium.core.util;

import cc.asylum.iridium.core.annotation.Internal;
import cc.asylum.iridium.core.result.Result;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Helpers for reading classpath/URL resources and deriving their source labels.
 */
@Internal
public final class ResourceUtils {

  private ResourceUtils() {
  }

  /**
   * Reads the full contents of {@code url} as UTF-8 text.
   *
   * @param url the resource URL to read
   * @return the decoded text, or an {@link IOException}
   */
  public static Result<String, IOException> readUtf8(final URL url) {
    return Result.of(() -> {
      try (InputStream stream = url.openStream()) {
        return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
      }
    });
  }

  /**
   * Loads a {@link Properties} file from {@code url}.
   *
   * @param url the resource URL to load
   * @return the loaded properties, or an {@link IOException}
   */
  public static Result<Properties, IOException> loadProperties(final URL url) {
    return Result.of(() -> {
      final Properties properties = new Properties();
      try (InputStream stream = url.openStream()) {
        properties.load(stream);
      }
      return properties;
    });
  }

  /**
   * Resolves a human-readable source name (JAR file name or classes directory)
   * from a resource URL and its known relative suffix.
   *
   * @param resourceUrl the located resource URL
   * @param suffix the relative resource path suffix
   * @return the resolved source label, falling back to {@code resourceUrl.toString()}
   */
  public static String resolveSource(final URL resourceUrl, final String suffix) {
    final String raw = resourceUrl.toString();
    return Result.of(() -> extractSourceName(resourceUrl, suffix)).unwrapOr(raw);
  }

  private static String extractSourceName(final URL resourceUrl, final String suffix) throws Exception {
    final String raw = resourceUrl.toString();
    if ("jar".equals(resourceUrl.getProtocol())) {
      final int bang = raw.indexOf("!/");
      final String jarPart = bang > 4 ? raw.substring(4, bang) : raw;
      final Path path = Path.of(URI.create(jarPart));
      return path.getFileName() == null ? path.toString() : path.getFileName().toString();
    }
    if ("file".equals(resourceUrl.getProtocol())) {
      final String normalized = PathUtils.toUnixPath(Path.of(resourceUrl.toURI()));
      return normalized.endsWith("/" + suffix)
        ? normalized.substring(0, normalized.length() - suffix.length() - 1)
        : normalized;
    }
    return raw;
  }
}
