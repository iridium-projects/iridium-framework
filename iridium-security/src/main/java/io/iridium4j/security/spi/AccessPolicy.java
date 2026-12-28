package io.iridium4j.security.spi;

import io.iridium4j.security.model.SecurityContext;
import io.iridium4j.security.model.SecurityDecision;
import io.iridium4j.web.router.Request;

/**
 * Custom authorization policy referenced via
 * {@link io.iridium4j.security.annotation.SecurityPolicy} and injected from
 * {@link io.iridium4j.core.bean.BeanPool}.
 */
public interface AccessPolicy {

  /**
   * Evaluates whether the request is permitted under the current security
   * context.
   *
   * @param request the incoming HTTP request
   * @param context the resolved security context
   * @return {@link SecurityDecision#allow()} or a denial decision
   */
  SecurityDecision evaluate(final Request request, final SecurityContext context);
}
