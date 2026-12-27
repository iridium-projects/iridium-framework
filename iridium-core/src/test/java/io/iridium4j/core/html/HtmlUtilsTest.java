package io.iridium4j.core.html;

import io.iridium4j.core.util.HtmlUtils;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

final class HtmlUtilsTest {

  @Test
  void escapeReplacesMarkup() {
    assertNull(HtmlUtils.escape(null));
    assertEquals("a&amp;b&lt;c&gt;d&quot;e&#39;", HtmlUtils.escape("a&b<c>d\"e'"));
    assertEquals("plain", HtmlUtils.escape("plain"));
  }
}
