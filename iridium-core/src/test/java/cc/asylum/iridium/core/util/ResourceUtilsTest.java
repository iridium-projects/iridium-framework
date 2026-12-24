package cc.asylum.iridium.core.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ResourceUtilsTest {

  @Test
  void readsUtf8PropertiesAndEnumeratesClasspathResources(@TempDir final Path tempDir) throws IOException {
    final Path textFile = tempDir.resolve("hello.txt");
    Files.writeString(textFile, "hello world", StandardCharsets.UTF_8);

    final Path propsFile = tempDir.resolve("META-INF/iridium/module.properties");
    Files.createDirectories(propsFile.getParent());
    Files.writeString(propsFile, "kind=module\nname=test\n", StandardCharsets.UTF_8);

    final String text = ResourceUtils.readUtf8(textFile.toUri().toURL()).unwrap();
    assertEquals("hello world", text);

    final Properties props = ResourceUtils.loadProperties(propsFile.toUri().toURL()).unwrap();
    assertEquals("module", props.getProperty("kind"));
    assertEquals("test", props.getProperty("name"));

    try (URLClassLoader loader = new URLClassLoader(new URL[]{tempDir.toUri().toURL()}, ClassLoader.getPlatformClassLoader())) {
      final List<URL> found = ClassLoaderUtils.resources(loader, "META-INF/iridium/module.properties").unwrap();
      assertEquals(1, found.size());
      final String source = ResourceUtils.resolveSource(found.getFirst(), "META-INF/iridium/module.properties");
      assertEquals(PathUtils.toUnixPath(tempDir), source);
    }
  }

  @Test
  void resolvesJarFileNameFromJarUrl() throws Exception {
    final URL jarUrl = URI.create("jar:file:///opt/libs/iridium-core-27.0.0.jar!/META-INF/iridium/bean-graph.json").toURL();
    final String source = ResourceUtils.resolveSource(jarUrl, "META-INF/iridium/bean-graph.json");
    assertEquals("iridium-core-27.0.0.jar", source);
    assertTrue(ResourceUtils.readUtf8(URI.create("file:///nonexistent/iridium-missing.txt").toURL()).isErr());
  }
}
