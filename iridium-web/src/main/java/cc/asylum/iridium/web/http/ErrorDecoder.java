package cc.asylum.iridium.web.http;

/**
 * Converts a failed HTTP response into an exception for generated clients.
 */
@FunctionalInterface
public interface ErrorDecoder {

  /**
   * Builds the exception thrown for a failed response.
   *
   * @param status the HTTP status code
   * @param reason the HTTP reason phrase
   * @param body the response body, possibly {@code null}
   * @return the exception to throw
   */
  Exception decode(final int status, final String reason, final byte[] body);

  /**
   * Default decoder that wraps the status, reason and body in an
   * {@link IllegalStateException}.
   */
  ErrorDecoder DEFAULT = (status, reason, body) -> new IllegalStateException(status + " " + reason + (body == null || body.length == 0 ? "" : ": " + new String(body)));
}
