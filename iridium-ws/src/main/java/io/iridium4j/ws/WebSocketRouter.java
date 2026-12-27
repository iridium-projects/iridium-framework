package io.iridium4j.ws;

import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.component.Component;
import io.iridium4j.core.result.Result;
import io.iridium4j.core.util.PathUtils;
import io.iridium4j.core.util.StringUtils;
import io.iridium4j.session.WebSocketSession;
import io.iridium4j.validation.ConstraintViolation;
import io.iridium4j.validation.Validation;
import io.iridium4j.ws.handler.WebSocketHandler;

import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Transport independent WebSocket dispatcher. It maps a connection path to an
 * {@link WebSocketEndpoint}, decodes the frame with the session codec, validates
 * the payload, then invokes the matching handler.
 */
@Component
public final class WebSocketRouter implements WebSocketHandler {

  private final Map<String, WebSocketEndpoint> endpoints = new ConcurrentHashMap<>();
  private final Map<WebSocketSession, WebSocketEndpoint> active = new ConcurrentHashMap<>();

  /**
   * Returns the endpoint for a path, creating it if it does not exist.
   *
   * @param path the endpoint path
   * @return the existing or newly created endpoint
   */
  public WebSocketEndpoint endpoint(final String path) {
    final String normalized = PathUtils.normalize(path);
    return endpoints.computeIfAbsent(normalized, WebSocketEndpoint::new);
  }

  /**
   * Returns the currently connected sessions.
   *
   * @return an immutable snapshot of the active sessions
   */
  public Set<WebSocketSession> sessions() {
    return Set.copyOf(active.keySet());
  }

  /**
   * Attaches a session to its endpoint, negotiates the codec and invokes the
   * endpoint's open handler.
   *
   * @param session the newly opened session
   */
  @Override
  public void onOpen(final WebSocketSession session) {
    final WebSocketEndpoint endpoint = endpoints.get(PathUtils.normalize(session.path()));
    if (endpoint == null) {
      close(session, WebSocketSession.POLICY_VIOLATION, "No WebSocket endpoint for " + session.path());
      return;
    }

    if (!StringUtils.blank(session.protocol())) {
      try {
        session.codec(WebSocketCodecs.select(session.protocol()));
      } catch (final RuntimeException unknown) {
        close(session, WebSocketSession.POLICY_VIOLATION, unknown.getMessage());
        return;
      }
    }

    active.put(session, endpoint);

    if (endpoint.open() != null) {
      try {
        endpoint.open().open(session);
      } catch (final Exception failure) {
        onError(session, failure);
      }
    }
  }

  /**
   * Decodes, validates and dispatches an inbound frame to its handler.
   *
   * @param session the sending session
   * @param text the raw frame text
   */
  @Override
  public void onMessage(final WebSocketSession session, final String text) {
    final WebSocketEndpoint endpoint = active.get(session);
    if (endpoint == null) {
      close(session, WebSocketSession.POLICY_VIOLATION, "Session is not attached to an endpoint");
      return;
    }

    final WebSocketFrame frame;
    try {
      frame = WebSocketFrame.decode(text);
    } catch (final IllegalArgumentException malformed) {
      close(session, WebSocketSession.POLICY_VIOLATION, malformed.getMessage());
      return;
    }

    final WebSocketMessageRoute route = endpoint.message(frame.type());
    if (route == null) {
      failure(session, "unknown_type", "Unknown message type '" + frame.type() + "'", List.of());
      return;
    }

    final Result<?, Exception> decoded = session.codec().decode(frame.payload(), route.type());
    if (decoded.isErr()) {
      failure(session, "invalid_message", decoded.unwrapErr().getMessage(), List.of());
      return;
    }

    final Object message = Validation.escape(decoded.unwrap());
    final Result<Object, List<ConstraintViolation>> valid = Validation.validate(message);
    if (valid.isErr()) {
      failure(session, "validation_failed", "Message failed validation", valid.unwrapErr());
      return;
    }

    try {
      final Object response = route.handler().handle(session, valid.unwrap());
      if (response == null) {
        return;
      }

      if (route.sendTo() == null) {
        session.send(response);
        return;
      }

      broadcast(route.sendTo(), response);
    } catch (final Exception failure) {
      onError(session, failure);
    }
  }

  /**
   * Detaches a session and invokes the endpoint's close handler.
   *
   * @param session the closing session
   * @param status the close status code
   * @param reason the close reason
   */
  @Override
  public void onClose(final WebSocketSession session, final int status, final String reason) {
    final WebSocketEndpoint endpoint = active.remove(session);
    if (endpoint == null || endpoint.close() == null) {
      return;
    }

    try {
      endpoint.close().close(session, status, reason);
    } catch (final Exception ignored) {
    }
  }

  /**
   * Invokes the endpoint's error handler, closing the session if none is
   * registered.
   *
   * @param session the affected session
   * @param error the failure
   */
  @Override
  public void onError(final WebSocketSession session, final Throwable error) {
    final WebSocketEndpoint endpoint = active.get(session);
    if (endpoint == null || endpoint.error() == null) {
      close(session, WebSocketSession.POLICY_VIOLATION, messageOf(error));
      return;
    }

    try {
      endpoint.error().error(session, error);
    } catch (final Exception ignored) {
    }
  }

  /**
   * Sends a message to every session attached to an endpoint.
   *
   * @param endpoint the target endpoint path, or {@code null}/blank to send to
   *     all sessions
   * @param message the message to broadcast
   */
  public void broadcast(final String endpoint, final Object message) {
    final String target = StringUtils.blank(endpoint) ? null : PathUtils.normalize(endpoint);

    for (final Map.Entry<WebSocketSession, WebSocketEndpoint> entry : active.entrySet()) {
      if (target != null && !target.equals(entry.getValue().path())) {
        continue;
      }

      try {
        entry.getKey().send(message);
      } catch (final Exception failure) {
        onError(entry.getKey(), failure);
      }
    }
  }

  /**
   * Removes all registered endpoints and active sessions from this router.
   */
  public void clear() {
    this.endpoints.clear();
    this.active.clear();
  }

  /**
   * Creates or reloads a router populated by all registered
   * {@link WebSocketRegistrar} providers against {@link BeanPool#instance()}.
   *
   * @return the populated router
   */
  public static WebSocketRouter load() {
    return load(BeanPool.instance());
  }

  /**
   * Creates or reloads a router populated by all registered
   * {@link WebSocketRegistrar} providers against {@code pool}. When a
   * {@link WebSocketRouter} bean exists in {@code pool}, it is cleared and
   * repopulated in place so beans injecting the router observe active endpoints.
   *
   * @param pool the bean pool supplying WebSocket controller instances
   * @return the populated router
   */
  public static WebSocketRouter load(final BeanPool pool) {
    final BeanPool effectivePool = pool != null ? pool : BeanPool.instance();
    final WebSocketRouter router = effectivePool.find(WebSocketRouter.class).orElseGet(WebSocketRouter::new);
    router.clear();

    for (final WebSocketRegistrar registrar : ServiceLoader.load(WebSocketRegistrar.class)) {
      registrar.register(router, effectivePool);
    }

    return router;
  }

  private void failure(
      final WebSocketSession session,
      final String code,
      final String message,
      final List<ConstraintViolation> violations
  ) {
    try {
      final WebSocketError error = new WebSocketError(
          code, message == null ? code : message, List.copyOf(violations));
      session.send(WebSocketError.TYPE, error.payload());
    } catch (final Exception failure) {
      onError(session, failure);
    }
  }

  private static void close(final WebSocketSession session, final int status, final String reason) {
    try {
      session.close(status, reason == null ? "" : reason);
    } catch (final Exception ignored) {
    }
  }

  private static String messageOf(final Throwable error) {
    if (error == null) {
      return "WebSocket error";
    }

    return error.getMessage() == null ? error.getClass().getName() : error.getMessage();
  }
}
