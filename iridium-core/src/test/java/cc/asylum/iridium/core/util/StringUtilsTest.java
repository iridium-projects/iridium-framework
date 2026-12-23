package cc.asylum.iridium.core.util;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class StringUtilsTest {

  @Test
  void firstNonBlankSkipsEmptyValues() {
    assertNull(StringUtils.firstNonBlank((String[]) null));
    assertNull(StringUtils.firstNonBlank(null, "  ", ""));
    assertEquals("kept", StringUtils.firstNonBlank(null, " ", "kept", "later"));
  }

  @Test
  void capitalizesAndDecapitalizes() {
    assertNull(StringUtils.capitalize(null));
    assertEquals("", StringUtils.capitalize(""));
    assertEquals("Name", StringUtils.capitalize("name"));
    assertEquals("URL", StringUtils.capitalize("URL"));
    assertNull(StringUtils.decapitalize(null));
    assertEquals("", StringUtils.decapitalize(""));
    assertEquals("name", StringUtils.decapitalize("Name"));
  }

  @Test
  void quoteEscapesSpecialCharacters() {
    assertEquals("null", StringUtils.quote(null));
    assertEquals("\"a\\\\b\\\"c\\n\\r\"", StringUtils.quote("a\\b\"c\n\r"));
  }

  @Test
  void blankAndSplit() {
    assertTrue(StringUtils.blank(null));
    assertTrue(StringUtils.blank(" \t"));
    assertFalse(StringUtils.blank("x"));
    assertEquals(List.of(), StringUtils.split(null, ','));
    assertEquals(List.of(), StringUtils.split("", ','));
    assertEquals(List.of("a", "b", "c"), StringUtils.split(" a , , b,c ", ','));
    assertEquals(List.of("a", "b"), StringUtils.split("a,b,", ','));
    assertEquals(List.of("cc", "asylum", "iridium"), StringUtils.split("cc.asylum..iridium", '.'));
    assertEquals(List.of("left", "right"), StringUtils.split("left | right", '|'));
  }

  @Test
  void simpleNameAndPackageName() {
    assertNull(StringUtils.simpleName(null));
    assertEquals("", StringUtils.simpleName(""));
    assertEquals("NameUtils", StringUtils.simpleName("cc.asylum.iridium.core.util.NameUtils"));
    assertEquals("NameUtils", StringUtils.simpleName("NameUtils"));

    assertEquals("", StringUtils.packageName(null));
    assertEquals("", StringUtils.packageName(""));
    assertEquals("", StringUtils.packageName("NameUtils"));
    assertEquals("cc.asylum.iridium.core.util", StringUtils.packageName("cc.asylum.iridium.core.util.NameUtils"));
  }

  @Test
  void stripPrefixAndSuffix() {
    assertNull(StringUtils.stripSuffix(null, ".class"));
    assertEquals("Demo", StringUtils.stripSuffix("Demo.class", ".class"));
    assertEquals("Demo.java", StringUtils.stripSuffix("Demo.java", ".class"));
    assertEquals("Demo", StringUtils.stripSuffix("Demo", ""));
    assertEquals("Demo", StringUtils.stripSuffix("Demo", null));

    assertNull(StringUtils.stripPrefix(null, "pre_"));
    assertEquals("name", StringUtils.stripPrefix("pre_name", "pre_"));
    assertEquals("other_name", StringUtils.stripPrefix("other_name", "pre_"));
    assertEquals("name", StringUtils.stripPrefix("name", ""));
    assertEquals("name", StringUtils.stripPrefix("name", null));
  }

  @Test
  void toUpperAsciiNormalizesLetters() {
    assertEquals("", StringUtils.toUpperAscii(null));
    assertEquals("", StringUtils.toUpperAscii(""));
    final String alreadyUpper = "GET";
    assertSame(alreadyUpper, StringUtils.toUpperAscii(alreadyUpper));
    assertEquals("POST", StringUtils.toUpperAscii("post"));
    assertEquals("DELETE", StringUtils.toUpperAscii("DeLeTe"));
  }

  @Test
  void truthyParsesBooleanStrings() {
    assertNull(StringUtils.truthy(null));
    assertEquals(Boolean.TRUE, StringUtils.truthy(" YES "));
    assertEquals(Boolean.TRUE, StringUtils.truthy("true"));
    assertEquals(Boolean.TRUE, StringUtils.truthy("on"));
    assertEquals(Boolean.TRUE, StringUtils.truthy("1"));
    assertEquals(Boolean.FALSE, StringUtils.truthy("No"));
    assertEquals(Boolean.FALSE, StringUtils.truthy("false"));
    assertEquals(Boolean.FALSE, StringUtils.truthy("off"));
    assertEquals(Boolean.FALSE, StringUtils.truthy("0"));
    assertNull(StringUtils.truthy("maybe"));
  }

  @Test
  void utf8AndTrim() {
    assertNull(StringUtils.utf8((byte[]) null));
    assertNull(StringUtils.utf8(new byte[0]));
    assertEquals("hi", StringUtils.utf8("hi".getBytes(StandardCharsets.UTF_8)));
    assertEquals(0, StringUtils.utf8((String) null).length);
    assertEquals("hi", new String(StringUtils.utf8("hi"), StandardCharsets.UTF_8));
    assertEquals("", StringUtils.trim(null, '/'));
    assertEquals("ab", StringUtils.trim("//ab//", '/'));
    assertEquals("", StringUtils.trim("///", '/'));
    assertEquals("ab", StringUtils.trim("ab", '/'));
  }
}
