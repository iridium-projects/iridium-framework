package io.iridium4j.core.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

final class HttpHeaderUtilsTest {

  @Test
  void acceptsValidRfc9110HeaderNames() {
    assertEquals("Content-Type", HttpHeaderUtils.validateHeaderName("Content-Type"));
    assertEquals("X-Custom_Header.1", HttpHeaderUtils.validateHeaderName("X-Custom_Header.1"));
    assertEquals("!#$%&'*+-.^_`|~09azAZ", HttpHeaderUtils.validateHeaderName("!#$%&'*+-.^_`|~09azAZ"));
  }

  @Test
  void rejectsInvalidHeaderNames() {
    assertThrows(IllegalArgumentException.class, () -> HttpHeaderUtils.validateHeaderName(null));
    assertThrows(IllegalArgumentException.class, () -> HttpHeaderUtils.validateHeaderName(""));
    assertThrows(IllegalArgumentException.class, () -> HttpHeaderUtils.validateHeaderName("Bad Name"));
    assertThrows(IllegalArgumentException.class, () -> HttpHeaderUtils.validateHeaderName("X-Test:Evil"));
    assertThrows(IllegalArgumentException.class, () -> HttpHeaderUtils.validateHeaderName("X-Test\r\nInjected"));
    assertThrows(IllegalArgumentException.class, () -> HttpHeaderUtils.validateHeaderName("X-Test\0"));
    assertThrows(IllegalArgumentException.class, () -> HttpHeaderUtils.validateHeaderName("X-Test(1)"));
    assertThrows(IllegalArgumentException.class, () -> HttpHeaderUtils.validateHeaderName("X-Test/1"));
    assertThrows(IllegalArgumentException.class, () -> HttpHeaderUtils.validateHeaderName("X-Test\u0080"));
  }

  @Test
  void acceptsValidHeaderValues() {
    assertEquals("", HttpHeaderUtils.validateHeaderValue(""));
    assertEquals("application/json; charset=utf-8", HttpHeaderUtils.validateHeaderValue("application/json; charset=utf-8"));
    assertEquals("value\twith\ttabs and spaces", HttpHeaderUtils.validateHeaderValue("value\twith\ttabs and spaces"));
    assertEquals("obs-text-\u0080\u00FF", HttpHeaderUtils.validateHeaderValue("obs-text-\u0080\u00FF"));
  }

  @Test
  void rejectsInvalidHeaderValues() {
    assertThrows(IllegalArgumentException.class, () -> HttpHeaderUtils.validateHeaderValue(null));
    assertThrows(IllegalArgumentException.class, () -> HttpHeaderUtils.validateHeaderValue("foo\r\nSet-Cookie: evil=1"));
    assertThrows(IllegalArgumentException.class, () -> HttpHeaderUtils.validateHeaderValue("foo\nbar"));
    assertThrows(IllegalArgumentException.class, () -> HttpHeaderUtils.validateHeaderValue("foo\rbar"));
    assertThrows(IllegalArgumentException.class, () -> HttpHeaderUtils.validateHeaderValue("foo\0bar"));
    assertThrows(IllegalArgumentException.class, () -> HttpHeaderUtils.validateHeaderValue("foo\u000Bbar"));
    assertThrows(IllegalArgumentException.class, () -> HttpHeaderUtils.validateHeaderValue("foo\u001Fbar"));
    assertThrows(IllegalArgumentException.class, () -> HttpHeaderUtils.validateHeaderValue("foo\u007Fbar"));
    assertThrows(IllegalArgumentException.class, () -> HttpHeaderUtils.validateHeaderValue("foo\u0100bar"));
  }
}
