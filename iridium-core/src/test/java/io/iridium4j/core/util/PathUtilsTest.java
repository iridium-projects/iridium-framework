package io.iridium4j.core.util;

import io.iridium4j.core.result.Result;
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

  @Test
  void decodePathNormalizesAndDecodesValidPaths() {
    final PathUtils.DecodedPath root = PathUtils.decodePath("/").unwrap();
    assertEquals("/", root.path());
    assertArrayEquals(new String[] {""}, root.segments());

    final PathUtils.DecodedPath empty = PathUtils.decodePath("").unwrap();
    assertEquals("/", empty.path());
    assertArrayEquals(new String[] {""}, empty.segments());

    final PathUtils.DecodedPath queryOnly = PathUtils.decodePath("?a=1").unwrap();
    assertEquals("/", queryOnly.path());
    assertArrayEquals(new String[] {""}, queryOnly.segments());

    final PathUtils.DecodedPath fast = PathUtils.decodePath("/users/42/?expand=true").unwrap();
    assertEquals("/users/42", fast.path());
    assertArrayEquals(new String[] {"", "users", "42"}, fast.segments());

    final PathUtils.DecodedPath relative = PathUtils.decodePath("items/123").unwrap();
    assertEquals("/items/123", relative.path());
    assertArrayEquals(new String[] {"", "items", "123"}, relative.segments());

    final PathUtils.DecodedPath encoded = PathUtils.decodePath("/users/hello%20world/caf%C3%A9?x=1").unwrap();
    assertEquals("/users/hello world/caf\u00E9", encoded.path());
    assertArrayEquals(new String[] {"", "users", "hello world", "caf\u00E9"}, encoded.segments());

    final PathUtils.DecodedPath hidden = PathUtils.decodePath("/files/.hidden/a..b").unwrap();
    assertEquals("/files/.hidden/a..b", hidden.path());
    assertArrayEquals(new String[] {"", "files", ".hidden", "a..b"}, hidden.segments());
  }

  @Test
  void decodePathRejectsTraversalEmptySegmentsAndIllegalEncodings() {
    final String[] rejected = {
      "//",
      "/a//b",
      "/a//",
      "/.",
      "/..",
      "/a/./b",
      "/a/../b",
      "/a/%2e/b",
      "/a/%2E%2e/b",
      "/a/.%2e/b",
      "/a%2Fb",
      "/a%2fb",
      "/a%00b",
      "/a%0Ab",
      "/a%0Db",
      "/a%1Fb",
      "/a%7Fb",
      "/a\u0000b",
      "/a\nb",
      "/a\u007Fb",
      "/a%",
      "/a%2",
      "/a%ZZ",
      "/a/%C3%28",
      "/a/%C0%AF",
      "/a/%ED%A0%80"
    };

    for (final String raw : rejected) {
      final Result<PathUtils.DecodedPath, String> result = PathUtils.decodePath(raw);
      assertTrue(result.isErr(), () -> "Expected rejection for path: " + raw);
    }
  }
}
