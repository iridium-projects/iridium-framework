package cc.asylum.iridium.ws;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

final class WebSocketFrameTest {

  @Test
  void roundTripsTypeAndPayload() {
    final WebSocketFrame frame = new WebSocketFrame("hello", "{\"text\":\"a\\nb\"}");
    assertEquals(frame, WebSocketFrame.decode(frame.encode()));
    assertEquals("hello", WebSocketFrame.decode("hello\n").type());
    assertEquals("", WebSocketFrame.decode("hello\n").payload());
  }

  @Test
  void rejectsMalformedFrames() {
    assertThrows(IllegalArgumentException.class, () -> WebSocketFrame.decode(null));
    assertThrows(IllegalArgumentException.class, () -> WebSocketFrame.decode("no-newline"));
    assertThrows(IllegalArgumentException.class, () -> WebSocketFrame.decode("\npayload"));
    assertThrows(IllegalArgumentException.class, () -> new WebSocketFrame("bad\ntype", "payload"));
  }
}
