package cc.asylum.iridium.web.response;

import cc.asylum.iridium.core.annotation.Internal;
import cc.asylum.iridium.core.result.Result;
import cc.asylum.iridium.core.util.Strings;
import cc.asylum.iridium.serialization.Serializers;

import java.io.OutputStream;
import java.util.Map.Entry;

/**
 * Serializes response bodies according to their {@link ResponseType}.
 */
@Internal
public final class ResponseWriter {

  /**
   * Serializes the response body to bytes.
   *
   * @param response the response to serialize
   * @return the serialized bytes wrapped in a {@link Result}
   */
  public Result<byte[], Exception> writeBody(final Response<?> response) {
    return Result.of(() -> {
      final Object body = response.body();
      if (body == null) {
        return new byte[0];
      }

      return switch (response.responseType()) {
        case BYTES -> bytes(body);
        case TEXT -> text(body);
        case JSON -> value(Serializers.json().serializeBytes(body));
        case XML -> value(Serializers.xml().serializeBytes(body));
      };
    });
  }

  /**
   * Serializes the response body and writes it to the given stream.
   *
   * @param response the response to serialize
   * @param out the destination stream
   * @throws Exception if serialization or writing fails
   */
  public void writeBody(final Response<?> response, final OutputStream out) throws Exception {
    final Result<byte[], Exception> body = writeBody(response);
    if (body.isErr()) {
      throw body.unwrapErr();
    }

    out.write(body.unwrap());
  }

  /**
   * Resolves the content type for a response, honoring an explicit
   * {@code Content-Type} header.
   *
   * @param response the response
   * @return the content type, or {@code null} when there is no body
   */
  public String contentType(final Response<?> response) {
    for (final Entry<String, String> header : response.headers().entrySet()) {
      if (header.getKey().equalsIgnoreCase("Content-Type")) {
        return header.getValue();
      }
    }

    if (response.body() == null) {
      return null;
    }

    final String header = response.responseType().header();
    return header.isBlank() ? null : header;
  }

  private static byte[] bytes(final Object body) {
    return switch (body) {
      case final byte[] raw -> raw;
      case final CharSequence value -> Strings.utf8(value.toString());
      default -> throw new IllegalArgumentException(
          "BYTES response body must be byte[] or CharSequence, got " + body.getClass().getName());
    };
  }

  private static byte[] text(final Object body) {
    return switch (body) {
      case final CharSequence value -> Strings.utf8(value.toString());
      case final byte[] raw -> raw;
      default -> throw new IllegalArgumentException(
          "TEXT response body must be CharSequence or byte[], got " + body.getClass().getName());
    };
  }

  private static <T> T value(final Result<T, Exception> result) {
    return result.unwrapOrElse(error -> {
      if (error instanceof final RuntimeException runtime) {
        throw runtime;
      }
      throw new IllegalStateException("Unable to serialize response body", error);
    });
  }
}
