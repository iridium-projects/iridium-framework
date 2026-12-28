package io.iridium4j.security.spi;

import io.iridium4j.web.response.Response;
import io.iridium4j.web.router.Request;

/**
 * Optional DI hook for customizing HTTP responses produced when authentication
 * or authorization fails.
 */
public interface SecurityFailureHandler {

  /**
   * Builds the HTTP response for an authentication failure ({@code 401}).
   *
   * @param request the incoming HTTP request
   * @param reason  human-readable denial reason
   * @return the HTTP response to return to the client
   */
  Response<?> onUnauthorized(final Request request, final String reason);

  /**
   * Builds the HTTP response for an authorization failure ({@code 403}).
   *
   * @param request the incoming HTTP request
   * @param reason  human-readable denial reason
   * @return the HTTP response to return to the client
   */
  Response<?> onForbidden(final Request request, final String reason);
}
