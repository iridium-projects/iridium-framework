package cc.asylum.iridium.web.response;

public enum ResponseType {

  BYTES("application/octet-stream"),
  TEXT("text/plain; charset=utf-8"),
  XML("application/xml"),
  JSON("application/json");

  private final String header;

  ResponseType(final String header) {
    this.header = header;
  }

  public String header() {
    return header;
  }

  public static ResponseType of(final Object body) {
    return switch (body) {
      case null -> BYTES;
      case final byte[] _ -> BYTES;
      case final CharSequence _ -> TEXT;
      default -> JSON;
    };
  }
}
