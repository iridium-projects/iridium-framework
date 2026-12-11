package cc.asylum.iridium.web.controller.parameter;

/**
 * Identifies where a controller parameter value is read from.
 */
public enum BindingSource {
  /** A variable captured from the request path. */
  PATH,
  /** A query-string parameter. */
  QUERY,
  /** A request header value. */
  HEADER,
  /** A cookie value. */
  COOKIE,
  /** The raw request body. */
  BODY
}
