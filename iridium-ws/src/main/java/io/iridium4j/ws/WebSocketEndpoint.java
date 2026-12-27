package io.iridium4j.ws;

import io.iridium4j.core.util.PathUtils;
import io.iridium4j.core.util.StringUtils;
import io.iridium4j.ws.handler.*;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Describes a WebSocket endpoint: its path, lifecycle handlers and per-type
 * message routes.
 *
 * <p>Endpoints are populated during startup through the chained {@code on*}
 * methods and are effectively read-only once built.
 */
public final class WebSocketEndpoint {

  private final String path;
  private final Map<String, WebSocketMessageRoute> messages = new LinkedHashMap<>();
  private WebSocketOpenHandler open;
  private WebSocketCloseHandler close;
  private WebSocketErrorHandler error;

  /**
   * Creates an endpoint for the given path, normalizing it with
   * {@link PathUtils#normalize(String)}.
   *
   * @param path the endpoint path
   */
  WebSocketEndpoint(final String path) {
    this.path = PathUtils.normalize(path);
  }

  /**
   * Returns the normalized endpoint path.
   *
   * @return the endpoint path
   */
  public String path() {
    return path;
  }

  /**
   * Returns the open handler, if any.
   *
   * @return the open handler, or {@code null} if none is registered
   */
  public WebSocketOpenHandler open() {
    return open;
  }

  /**
   * Returns the close handler, if any.
   *
   * @return the close handler, or {@code null} if none is registered
   */
  public WebSocketCloseHandler close() {
    return close;
  }

  /**
   * Returns the error handler, if any.
   *
   * @return the error handler, or {@code null} if none is registered
   */
  public WebSocketErrorHandler error() {
    return error;
  }

  /**
   * Returns the route registered for a message type name.
   *
   * @param type the wire message type
   * @return the route, or {@code null} if the type is not handled
   */
  public WebSocketMessageRoute message(final String type) {
    return messages.get(type);
  }

  /**
   * Returns an immutable snapshot of the message routes, keyed by type name.
   *
   * @return the message routes
   */
  public Map<String, WebSocketMessageRoute> messages() {
    return Map.copyOf(messages);
  }

  /**
   * Registers the handler invoked when a connection opens.
   *
   * @param handler the open handler
   * @return this endpoint, for chaining
   */
  public WebSocketEndpoint onOpen(final WebSocketOpenHandler handler) {
    this.open = Objects.requireNonNull(handler, "handler");
    return this;
  }

  /**
   * Registers a message handler that replies on the current connection.
   *
   * @param type the message type to handle
   * @param handler the message handler
   * @return this endpoint, for chaining
   */
  public WebSocketEndpoint onMessage(
      final Class<?> type,
      final WebSocketMessageHandler handler
  ) {
    return onMessage(type, null, handler);
  }

  /**
   * Registers a message handler with an optional destination.
   *
   * @param type the message type to handle
   * @param sendTo the destination for replies, or {@code null} to reply on the
   *     current connection
   * @param handler the message handler
   * @return this endpoint, for chaining
   */
  public WebSocketEndpoint onMessage(
      final Class<?> type,
      final String sendTo,
      final WebSocketMessageHandler handler
  ) {
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(handler, "handler");

    return route(type, sendTo, handler);
  }

  /**
   * Registers a handler for messages that require no reply, replying on the
   * current connection.
   *
   * @param type the message type to handle
   * @param handler the void message handler
   * @return this endpoint, for chaining
   */
  public WebSocketEndpoint onVoidMessage(
      final Class<?> type,
      final WebSocketVoidMessageHandler handler
  ) {
    return onVoidMessage(type, null, handler);
  }

  /**
   * Registers a handler for messages that require no reply.
   *
   * @param type the message type to handle
   * @param sendTo the destination for any replies, or {@code null} for the
   *     current connection
   * @param handler the void message handler
   * @return this endpoint, for chaining
   */
  public WebSocketEndpoint onVoidMessage(
      final Class<?> type,
      final String sendTo,
      final WebSocketVoidMessageHandler handler
  ) {
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(handler, "handler");

    return route(type, sendTo, (session, message) -> {
      handler.handle(session, message);
      return null;
    });
  }

  /**
   * Registers the handler invoked when a connection closes.
   *
   * @param handler the close handler
   * @return this endpoint, for chaining
   */
  public WebSocketEndpoint onClose(final WebSocketCloseHandler handler) {
    this.close = Objects.requireNonNull(handler, "handler");
    return this;
  }

  /**
   * Registers the handler invoked when a connection reports an error.
   *
   * @param handler the error handler
   * @return this endpoint, for chaining
   */
  public WebSocketEndpoint onError(final WebSocketErrorHandler handler) {
    this.error = Objects.requireNonNull(handler, "handler");
    return this;
  }

  private WebSocketEndpoint route(
      final Class<?> type,
      final String sendTo,
      final WebSocketMessageHandler handler
  ) {
    messages.put(MessageNames.of(type), new WebSocketMessageRoute(
        type,
        StringUtils.firstNonBlank(sendTo),
        handler));

    return this;
  }
}
