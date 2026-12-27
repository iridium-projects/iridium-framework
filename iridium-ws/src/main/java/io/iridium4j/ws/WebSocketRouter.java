package io.iridium4j.ws;

import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.component.Component;
import io.iridium4j.core.component.Inject;
import io.iridium4j.core.result.Result;
import io.iridium4j.core.util.PathUtils;
import io.iridium4j.core.util.StringUtils;
import io.iridium4j.session.WebSocketHandshake;
import io.iridium4j.session.WebSocketSession;
import io.iridium4j.validation.ConstraintViolation;
import io.iridium4j.validation.Validation;
import io.iridium4j.ws.handler.WebSocketHandler;
import io.iridium4j.ws.handler.WebSocketHandshakeDecision;
import io.iridium4j.ws.handler.WebSocketHandshakeInterceptor;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

/**
 * Transport-independent WebSocket dispatcher. Maps a connection path to a
 * {@link WebSocketEndpoint}, evaluates pre-upgrade handshake interceptors,
 * gates session visibility until {@code @OnOpen} succeeds, decodes and
 * validates frames, and dispatches to handlers with sanitized client errors.
 */
@Slf4j
@Component
public final class WebSocketRouter implements WebSocketHandler {

  private enum SessionState {
    OPENING,
    ACTIVE
  }

  private record SessionEntry(WebSocketEndpoint endpoint, SessionState state) {
  }

  private final Map<String, WebSocketEndpoint> endpoints = new ConcurrentHashMap<>();
  private final Map<WebSocketSession, SessionEntry> sessions = new ConcurrentHashMap<>();
  private final List<WebSocketHandshakeInterceptor> poolInterceptors = new CopyOnWriteArrayList<>();
  private final List<WebSocketHandshakeInterceptor> programmaticInterceptors = new CopyOnWriteArrayList<>();

  /**
   * Creates a standalone WebSocket router with no initial handshake
   * interceptors.
   */
  public WebSocketRouter() {
    this(List.of());
  }

  /**
   * Creates a WebSocket router wired with DI-managed handshake interceptors.
   *
   * @param interceptors managed handshake interceptors, possibly empty or {@code null}
   */
  @Inject
  public WebSocketRouter(final List<WebSocketHandshakeInterceptor> interceptors) {
    this.replacePoolInterceptors(interceptors);
  }

  /**
   * Returns the endpoint for a path, creating it if it does not exist.
   *
   * @param path the endpoint path
   * @return the existing or newly created endpoint
   */
  public WebSocketEndpoint endpoint(final String path) {
    final String normalized = PathUtils.normalize(path);
    return this.endpoints.computeIfAbsent(normalized, WebSocketEndpoint::new);
  }

  /**
   * Registers a programmatic global pre-upgrade handshake interceptor.
   *
   * @param interceptor the handshake interceptor
   * @return this router, for chaining
   */
  public WebSocketRouter beforeHandshake(final WebSocketHandshakeInterceptor interceptor) {
    Objects.requireNonNull(interceptor, "interceptor");
    this.addUnique(this.programmaticInterceptors, interceptor);
    return this;
  }

  /**
   * Evaluates global DI, programmatic, and endpoint-scoped handshake
   * interceptors before upgrading an incoming WebSocket connection.
   *
   * @param handshake the read-only HTTP upgrade handshake metadata
   * @return the aggregated accept decision or first rejection
   */
  @Override
  public WebSocketHandshakeDecision beforeHandshake(final WebSocketHandshake handshake) {
    Objects.requireNonNull(handshake, "handshake");
    final Set<WebSocketHandshakeInterceptor> visited = Collections.newSetFromMap(new IdentityHashMap<>());
    final List<WebSocketHandshakeInterceptor> chain = new ArrayList<>();

    for (final WebSocketHandshakeInterceptor interceptor : this.poolInterceptors) {
      if (visited.add(interceptor)) {
        chain.add(interceptor);
      }
    }
    for (final WebSocketHandshakeInterceptor interceptor : this.programmaticInterceptors) {
      if (visited.add(interceptor)) {
        chain.add(interceptor);
      }
    }

    final WebSocketEndpoint endpoint = this.endpoints.get(PathUtils.normalize(handshake.path()));
    if (endpoint != null) {
      for (final WebSocketHandshakeInterceptor interceptor : endpoint.handshakeInterceptors()) {
        if (visited.add(interceptor)) {
          chain.add(interceptor);
        }
      }
    }

    if (chain.isEmpty()) {
      return WebSocketHandshakeDecision.accept();
    }

    final Map<String, Object> attributes = new LinkedHashMap<>();
    for (final WebSocketHandshakeInterceptor interceptor : chain) {
      final WebSocketHandshakeDecision decision = interceptor.beforeHandshake(handshake);
      if (decision == null) {
        continue;
      }
      if (decision instanceof final WebSocketHandshakeDecision.Reject reject) {
        return reject;
      }
      if (decision instanceof final WebSocketHandshakeDecision.Accept accept) {
        attributes.putAll(accept.attributes());
      }
    }

    return attributes.isEmpty()
      ? WebSocketHandshakeDecision.accept()
      : WebSocketHandshakeDecision.accept(attributes);
  }

  /**
   * Returns the currently active, open sessions whose {@code @OnOpen}
   * lifecycle has completed.
   *
   * @return an immutable snapshot of the active sessions
   */
  public Set<WebSocketSession> sessions() {
    return this.sessions.entrySet().stream()
      .filter(entry -> entry.getValue().state() == SessionState.ACTIVE && !entry.getKey().isClosed())
      .map(Map.Entry::getKey)
      .collect(Collectors.toUnmodifiableSet());
  }

  /**
   * Attaches a session to its endpoint, negotiates the codec, invokes the
   * endpoint's open handler, and promotes the session to active only if
   * {@code @OnOpen} completes without throwing or closing the session.
   *
   * @param session the newly opened session
   */
  @Override
  public void onOpen(final WebSocketSession session) {
    final WebSocketEndpoint endpoint = this.endpoints.get(PathUtils.normalize(session.path()));
    if (endpoint == null) {
      log.warn("Rejected WebSocket connection for unknown endpoint '{}'", session.path());
      this.close(session, WebSocketSession.POLICY_VIOLATION, "Unknown WebSocket endpoint");
      return;
    }

    if (!StringUtils.blank(session.protocol())) {
      try {
        session.codec(WebSocketCodecs.select(session.protocol()));
      } catch (final RuntimeException unknown) {
        log.warn(
          "Rejected WebSocket connection on '{}' due to unsupported subprotocol '{}'",
          endpoint.path(),
          session.protocol(),
          unknown
        );
        this.close(session, WebSocketSession.POLICY_VIOLATION, "Unsupported subprotocol");
        return;
      }
    }

    if (session.isClosed()) {
      return;
    }

    this.sessions.put(session, new SessionEntry(endpoint, SessionState.OPENING));

    if (endpoint.open() != null) {
      try {
        endpoint.open().open(session);
      } catch (final Throwable failure) {
        this.sessions.remove(session);
        this.dispatchError(session, endpoint, failure);
        if (!session.isClosed()) {
          this.close(session, WebSocketSession.INTERNAL_ERROR, "Internal server error");
        }
        return;
      }
    }

    if (session.isClosed()) {
      this.sessions.remove(session);
      return;
    }

    this.sessions.computeIfPresent(
      session,
      (currentSession, currentEntry) -> currentEntry.state() == SessionState.OPENING && !currentSession.isClosed()
        ? new SessionEntry(endpoint, SessionState.ACTIVE)
        : null
    );
  }

  /**
   * Decodes, validates and dispatches an inbound frame to its handler for an
   * active, open session.
   *
   * @param session the sending session
   * @param text    the raw frame text
   */
  @Override
  public void onMessage(final WebSocketSession session, final String text) {
    final SessionEntry entry = this.sessions.get(session);
    if (entry == null || entry.state() != SessionState.ACTIVE || session.isClosed()) {
      if (!session.isClosed()) {
        this.close(session, WebSocketSession.POLICY_VIOLATION, "Session is not active");
      }
      return;
    }

    final WebSocketEndpoint endpoint = entry.endpoint();

    final WebSocketFrame frame;
    try {
      frame = WebSocketFrame.decode(text);
    } catch (final IllegalArgumentException malformed) {
      log.debug("Closing WebSocket session {} due to malformed frame", session.id(), malformed);
      this.sessions.remove(session);
      this.close(session, WebSocketSession.POLICY_VIOLATION, "Malformed WebSocket frame");
      return;
    }

    final WebSocketMessageRoute route = endpoint.message(frame.type());
    if (route == null) {
      this.failure(session, "unknown_type", "Unknown message type", List.of());
      return;
    }

    final Result<?, Exception> decoded = session.codec().decode(frame.payload(), route.type());
    if (decoded.isErr()) {
      log.debug(
        "Failed to decode WebSocket message '{}' on session {}",
        frame.type(),
        session.id(),
        decoded.unwrapErr()
      );
      this.failure(session, "invalid_message", "Invalid message payload", List.of());
      return;
    }

    final Object message = Validation.escape(decoded.unwrap());
    final Result<Object, List<ConstraintViolation>> valid = Validation.validate(message);
    if (valid.isErr()) {
      this.failure(session, "validation_failed", "Message failed validation", valid.unwrapErr());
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

      this.broadcast(route.sendTo(), response);
    } catch (final Throwable failure) {
      this.onError(session, failure);
    }
  }

  /**
   * Detaches a session and invokes the endpoint's close handler if the session
   * had completed {@code @OnOpen} and reached {@code ACTIVE} state.
   *
   * @param session the closing session
   * @param status  the close status code
   * @param reason  the close reason
   */
  @Override
  public void onClose(final WebSocketSession session, final int status, final String reason) {
    final SessionEntry entry = this.sessions.remove(session);
    if (entry == null || entry.state() != SessionState.ACTIVE || entry.endpoint().close() == null) {
      return;
    }

    try {
      entry.endpoint().close().close(session, status, reason);
    } catch (final Throwable failure) {
      log.warn("WebSocket @OnClose handler failed for session {}", session.id(), failure);
    }
  }

  /**
   * Logs the error server-side and invokes the endpoint's error handler,
   * closing the session with {@link WebSocketSession#INTERNAL_ERROR} ({@code 1011})
   * and a sanitized reason if no error handler is registered or if the error
   * handler itself throws.
   *
   * @param session the affected session
   * @param error   the failure
   */
  @Override
  public void onError(final WebSocketSession session, final Throwable error) {
    final SessionEntry entry = this.sessions.get(session);
    final WebSocketEndpoint endpoint = entry == null ? null : entry.endpoint();
    this.dispatchError(session, endpoint, error);
  }

  /**
   * Sends a message to every active, open session attached to an endpoint.
   *
   * @param endpoint the target endpoint path, or {@code null}/blank to send to
   *                 all active sessions
   * @param message  the message to broadcast
   */
  public void broadcast(final String endpoint, final Object message) {
    final String target = StringUtils.blank(endpoint) ? null : PathUtils.normalize(endpoint);

    for (final Map.Entry<WebSocketSession, SessionEntry> entry : this.sessions.entrySet()) {
      final WebSocketSession session = entry.getKey();
      final SessionEntry sessionEntry = entry.getValue();
      if (sessionEntry.state() != SessionState.ACTIVE || session.isClosed()) {
        continue;
      }
      if (target != null && !target.equals(sessionEntry.endpoint().path())) {
        continue;
      }

      try {
        session.send(message);
      } catch (final Throwable failure) {
        this.onError(session, failure);
      }
    }
  }

  /**
   * Removes all registered endpoints and active sessions from this router.
   */
  public void clear() {
    this.endpoints.clear();
    this.sessions.clear();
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
   * {@link WebSocketRegistrar} providers against {@code pool}, wiring any
   * {@link WebSocketHandshakeInterceptor} beans from {@code pool} while
   * preserving programmatic interceptors.
   *
   * @param pool the bean pool supplying WebSocket controller and interceptor instances
   * @return the populated router
   */
  public static WebSocketRouter load(final BeanPool pool) {
    final BeanPool effectivePool = pool != null ? pool : BeanPool.instance();
    final WebSocketRouter router = effectivePool.find(WebSocketRouter.class).orElseGet(WebSocketRouter::new);
    router.clear();
    router.replacePoolInterceptors(effectivePool.all(WebSocketHandshakeInterceptor.class));

    final List<WebSocketRegistrar> registrars = new ArrayList<>();
    for (final WebSocketRegistrar registrar : ServiceLoader.load(WebSocketRegistrar.class)) {
      registrars.add(registrar);
    }
    registrars.sort(Comparator.comparing(registrar -> registrar.getClass().getName()));

    for (final WebSocketRegistrar registrar : registrars) {
      registrar.register(router, effectivePool);
    }

    return router;
  }

  private void replacePoolInterceptors(final List<WebSocketHandshakeInterceptor> interceptors) {
    this.poolInterceptors.clear();
    if (interceptors == null) {
      return;
    }

    for (final WebSocketHandshakeInterceptor interceptor : interceptors) {
      if (interceptor != null) {
        this.addUnique(this.poolInterceptors, interceptor);
      }
    }
  }

  private void addUnique(
    final List<WebSocketHandshakeInterceptor> target,
    final WebSocketHandshakeInterceptor candidate
  ) {
    for (final WebSocketHandshakeInterceptor existing : target) {
      if (existing == candidate) {
        return;
      }
    }
    target.add(candidate);
  }

  private void dispatchError(
    final WebSocketSession session,
    final WebSocketEndpoint endpoint,
    final Throwable error
  ) {
    log.error("WebSocket error on session {} (path '{}')", session.id(), session.path(), error);
    if (endpoint == null || endpoint.error() == null) {
      this.sessions.remove(session);
      this.close(session, WebSocketSession.INTERNAL_ERROR, "Internal server error");
      return;
    }

    try {
      endpoint.error().error(session, error);
    } catch (final Throwable handlerFailure) {
      log.error("WebSocket @OnError handler threw on session {}", session.id(), handlerFailure);
      this.sessions.remove(session);
      this.close(session, WebSocketSession.INTERNAL_ERROR, "Internal server error");
    }
  }

  private void failure(
    final WebSocketSession session,
    final String code,
    final String message,
    final List<ConstraintViolation> violations
  ) {
    try {
      final WebSocketError error = new WebSocketError(
        code,
        message == null ? code : message,
        List.copyOf(violations)
      );
      session.send(WebSocketError.TYPE, error.payload());
    } catch (final Throwable failure) {
      this.onError(session, failure);
    }
  }

  private void close(final WebSocketSession session, final int status, final String reason) {
    try {
      session.close(status, reason == null ? "" : reason);
    } catch (final Exception ignored) {
    }
  }
}
