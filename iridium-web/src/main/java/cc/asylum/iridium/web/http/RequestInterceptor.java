package cc.asylum.iridium.web.http;

import java.util.Map;

/**
 * Hook that can inspect and mutate an outgoing client request.
 */
@FunctionalInterface
public interface RequestInterceptor {

  /**
   * Applies changes to the request template.
   *
   * @param template the mutable request template
   */
  void apply(final RequestTemplate template);

  /**
   * Mutable view of an outgoing client request.
   */
  interface RequestTemplate {

    /**
     * @return the HTTP method
     */
    String method();

    /**
     * @return the base URL
     */
    String url();

    /**
     * Replaces the base URL.
     *
     * @param url the new base URL
     * @return this template
     */
    RequestTemplate url(final String url);

    /**
     * @return the request path
     */
    String path();

    /**
     * Replaces the request path.
     *
     * @param path the new path
     * @return this template
     */
    RequestTemplate path(final String path);

    /**
     * @return the mutable header map
     */
    Map<String, String> headers();

    /**
     * Sets a request header.
     *
     * @param name the header name
     * @param value the header value
     * @return this template
     */
    RequestTemplate header(
      final String name,
      final String value);

    /**
     * @return the request body, possibly {@code null}
     */
    byte[] body();

    /**
     * Replaces the request body.
     *
     * @param body the new body
     * @return this template
     */
    RequestTemplate body(byte[] body);
  }
}
