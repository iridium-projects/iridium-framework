package cc.asylum.iridium.core.util;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

final class PathUtilsTest {

  @Test
  void joinTrimsSlashes() {
    assertEquals("/", PathUtils.join(null, null));
    assertEquals("/", PathUtils.join("", "/"));
    assertEquals("/tail", PathUtils.join("/", "tail"));
    assertEquals("/head", PathUtils.join("head/", ""));
    assertEquals("/head/tail", PathUtils.join("/head/", "/tail/"));
  }

  @Test
  void segmentsAndNormalize() {
    assertArrayEquals(new String[] {""}, PathUtils.segments(null));
    assertArrayEquals(new String[] {""}, PathUtils.segments(""));
    assertArrayEquals(new String[] {""}, PathUtils.segments("/"));
    assertArrayEquals(new String[] {"", "a", "b"}, PathUtils.segments("/a/b/"));
    assertArrayEquals(new String[] {"", "a"}, PathUtils.segments("a"));
    assertEquals("/", PathUtils.normalize(null));
    assertEquals("/", PathUtils.normalize(""));
    assertEquals("/a", PathUtils.normalize("a"));
    assertEquals("/a", PathUtils.normalize("/a/"));
    assertEquals("/", PathUtils.normalize("/"));
  }

  @Test
  void variableExtractsBracedNames() {
    assertNull(PathUtils.variable(null));
    assertNull(PathUtils.variable("{"));
    assertNull(PathUtils.variable("id"));
    assertNull(PathUtils.variable("{id"));
    assertNull(PathUtils.variable("id}"));
    assertEquals("id", PathUtils.variable("{id}"));
    assertEquals("", PathUtils.variable("{}"));
  }

  @Test
  void stripQueryAndToUnixPath() {
    assertEquals("/", PathUtils.stripQuery(null));
    assertEquals("/items", PathUtils.stripQuery("/items"));
    assertEquals("/items", PathUtils.stripQuery("/items?a=1&b=2"));
    assertEquals("", PathUtils.stripQuery("?only=query"));

    assertNull(PathUtils.toUnixPath(null));
    assertEquals("META-INF/services/foo", PathUtils.toUnixPath(Path.of("META-INF\\services\\foo")));
  }
}
