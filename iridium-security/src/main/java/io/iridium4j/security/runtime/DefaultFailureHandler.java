package io.iridium4j.security.runtime;

import io.iridium4j.core.annotation.Internal;
import io.iridium4j.core.component.Component;
import io.iridium4j.core.util.StringUtils;
import io.iridium4j.security.spi.SecurityFailureHandler;
import io.iridium4j.web.response.Response;
import io.iridium4j.web.router.Request;

/**
 * Default authentication and authorization failure response builder used when
 * an application does not provide a custom
 * {@link io.iridium4j.security.spi.SecurityFailureHandler} bean.
 */
@Internal
@Component
public final class DefaultFailureHandler implements SecurityFailureHandler {

  /**
   * Builds the default {@code 401 Unauthorized} response.
   *
   * @param request the incoming HTTP request
   * @param reason  the denial reason
   * @return a {@code 401} response
   */
  @Override
  public Response<?> onUnauthorized(final Request request, final String reason) {
    final String body = StringUtils.blank(reason) ? "Unauthorized" : reason;
    return Response.status(401).body(body);
  }

  /**
   * Builds the default {@code 403 Forbidden} response.
   *
   * @param request the incoming HTTP request
   * @param reason  the denial reason
   * @return a {@code 403} response
   */
  @Override
  public Response<?> onForbidden(final Request request, final String reason) {
    final String body = StringUtils.blank(reason) ? "Forbidden" : reason;
    return Response.status(403).body(body);
  }
}
