package cc.asylum.iridium.ws;

import java.util.Objects;

/**
 * A single WebSocket message frame consisting of a type header and payload.
 *
 * @param type the non-blank message type, which must not contain line breaks
 * @param payload the message payload
 */
public record WebSocketFrame(String type, String payload) {

  /**
   * Validates the frame, rejecting blank types or types containing line
   * breaks.
   *
   * @throws IllegalArgumentException if the type is invalid or either part is
   *     {@code null}
   */
  public WebSocketFrame {
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(payload, "payload");

    if (type.isBlank() || type.indexOf('\n') >= 0 || type.indexOf('\r') >= 0) {
      throw new IllegalArgumentException("Invalid WebSocket message type '" + type + "'");
    }
  }

  /**
   * Encodes the frame as {@code type + '\n' + payload}.
   *
   * @return the wire representation
   */
  public String encode() {
    return type + "\n" + payload;
  }

  /**
   * Decodes a wire frame, splitting on the first newline.
   *
   * @param text the wire text
   * @return the decoded frame
   * @throws IllegalArgumentException if the text is {@code null} or does not
   *     contain a message type
   */
  public static WebSocketFrame decode(final String text) {
    if (text == null) {
      throw new IllegalArgumentException("WebSocket frame must not be null");
    }

    final int newline = text.indexOf('\n');
    if (newline <= 0) {
      throw new IllegalArgumentException("Invalid WebSocket frame: missing message type");
    }

    return new WebSocketFrame(text.substring(0, newline).trim(), text.substring(newline + 1));
  }
}
