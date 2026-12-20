package cc.asylum.iridium.web.response;

import cc.asylum.iridium.web.view.View;

/**
 * Content types supported for response bodies.
 */
public enum ResponseType {

  /** Raw binary data. */
  BYTES("application/octet-stream"),
  /** Plain UTF-8 text. */
  TEXT("text/plain; charset=utf-8"),
  /** HTML document. */
  HTML("text/html; charset=utf-8"),
  /** XML-serialized data. */
  XML("application/xml"),
  /** JSON-serialized data. */
  JSON("application/json");

  private final String header;

  ResponseType(final String header) {
    this.header = header;
  }

  /**
   * @return the {@code Content-Type} header value for this type
   */
  public String header() {
    return header;
  }

  /**
   * Selects a response type for a body: byte arrays are {@link #BYTES},
   * {@link View} references are {@link #HTML}, character sequences are
   * {@link #TEXT} and anything else is {@link #JSON}.
   *
   * @param body the response body, possibly {@code null}
   * @return the matching response type
   */
  public static ResponseType of(final Object body) {
    return switch (body) {
      case null -> BYTES;
      case final byte[] _ -> BYTES;
      case final View _ -> HTML;
      case final CharSequence _ -> TEXT;
      default -> JSON;
    };
  }
}
