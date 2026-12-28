package io.iridium4j.security.spi;

import io.iridium4j.core.result.Result;
import io.iridium4j.security.model.SecurityError;
import io.iridium4j.security.model.SecurityPrincipal;
import io.iridium4j.web.router.Request;

import java.util.Optional;

/**
 * Authenticates an incoming HTTP {@link Request} into a
 * {@link SecurityPrincipal}.
 *
 * <p>Implementations are registered as {@code @Component} beans and evaluated
 * in order:
 * <ul>
 *   <li>Return {@code Result.ok(Optional.of(principal))} when this
 *       authenticator recognizes and validates the request's credentials.</li>
 *   <li>Return {@code Result.ok(Optional.empty())} when this authenticator
 *       does not apply to the request (allowing the next authenticator to run,
 *       or leaving the request anonymous).</li>
 *   <li>Return {@code Result.err(error)} when credentials are present but
 *       invalid or expired, immediately rejecting the request with
 *       {@code 401 Unauthorized}.</li>
 * </ul>
 */
public interface Authenticator {

  /**
   * Attempts to authenticate the incoming HTTP request.
   *
   * @param request the incoming HTTP request
   * @return an authenticated principal, empty when credentials are absent, or a
   *         {@link SecurityError} when presented credentials are invalid
   */
  Result<Optional<SecurityPrincipal>, SecurityError> authenticate(final Request request);
}
