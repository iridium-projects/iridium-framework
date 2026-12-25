package io.iridium4j.core.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

final class NameUtilsTest {

  @Test
  void binaryConvertsPaths() {
    assertNull(NameUtils.binary(null));
    assertEquals("io.iridium4j.NameUtils", NameUtils.binary("io/iridium4j/NameUtils.class"));
    assertEquals("io.iridium4j.NameUtils", NameUtils.binary("io\\iridium4j\\NameUtils"));
    assertEquals("NameUtils", NameUtils.binary("NameUtils"));
  }
}
