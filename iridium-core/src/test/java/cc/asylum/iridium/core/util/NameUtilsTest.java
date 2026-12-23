package cc.asylum.iridium.core.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

final class NameUtilsTest {

  @Test
  void binaryConvertsPaths() {
    assertNull(NameUtils.binary(null));
    assertEquals("cc.asylum.NameUtils", NameUtils.binary("cc/asylum/NameUtils.class"));
    assertEquals("cc.asylum.NameUtils", NameUtils.binary("cc\\asylum\\NameUtils"));
    assertEquals("NameUtils", NameUtils.binary("NameUtils"));
  }
}
