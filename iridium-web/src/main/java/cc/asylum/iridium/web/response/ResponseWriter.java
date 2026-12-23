package cc.asylum.iridium.web.response;

import cc.asylum.iridium.core.annotation.Internal;
import cc.asylum.iridium.core.result.Result;
import cc.asylum.iridium.core.util.StringUtils;
import cc.asylum.iridium.serialization.Serializers;
import cc.asylum.iridium.web.view.View;
import cc.asylum.iridium.web.view.Views;

import java.io.OutputStream;
import java.util.Map.Entry;
import java.util.Objects;

/**
 * Serializes response bodies according to their {@link ResponseType}.
 */
@Internal
public final class ResponseWriter {

  private final Views views;

  /**
   * Creates a response writer that resolves {@link View} bodies through
   * {@link Views#current()}.
   */
  public ResponseWriter() {
    this.views = null;
  }

  /**
   * Creates a response writer backed by the given {@link Views} registry.
   *
   * @param views the view registry used to resolve {@link View} bodies
   */
  public ResponseWriter(final Views views) {
    this.views = Objects.requireNonNull(views, "views");
  }

  /**
   * Serializes the response body to bytes.
   *
   * @param response the response to serialize
   * @return the serialized bytes wrapped in a {@link Result}
   */
  public Result<byte[], Exception> writeBody(final Response<?> response) {
    try {
      final Object body = response.body();
      if (body == null) {
        return Result.ok(new byte[0]);
      }

      return switch (response.responseType()) {
        case BYTES -> Result.ok(bytes(body));
        case TEXT -> Result.ok(text(body));
        case HTML -> Result.ok(html(body));
        case JSON -> Serializers.json().serializeBytes(body);
        case XML -> Serializers.xml().serializeBytes(body);
      };
    } catch (final Throwable error) {
      return err(error);
    }
  }

  @SuppressWarnings({"unchecked", "rawtypes"})
  private static Result<byte[], Exception> err(final Throwable error) {
    return (Result) Result.err(error);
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
      case final CharSequence value -> StringUtils.utf8(value.toString());
      default -> throw new IllegalArgumentException(
          "BYTES response body must be byte[] or CharSequence, got " + body.getClass().getName());
    };
  }

  private static byte[] text(final Object body) {
    return switch (body) {
      case final CharSequence value -> StringUtils.utf8(value.toString());
      case final byte[] raw -> raw;
      default -> throw new IllegalArgumentException(
          "TEXT response body must be CharSequence or byte[], got " + body.getClass().getName());
    };
  }

  private byte[] html(final Object body) {
    return switch (body) {
      case final View view -> (views != null ? views : Views.current()).loadBytes(view);
      case final CharSequence value -> StringUtils.utf8(value.toString());
      case final byte[] raw -> raw;
      default -> throw new IllegalArgumentException(
          "HTML response body must be View, CharSequence or byte[], got " + body.getClass().getName());
    };
  }

}
