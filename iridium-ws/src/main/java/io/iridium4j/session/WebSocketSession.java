package io.iridium4j.session;

import io.iridium4j.Session;
import io.iridium4j.core.result.Result;
import io.iridium4j.ws.MessageNames;
import io.iridium4j.ws.WebSocketCodec;
import io.iridium4j.ws.WebSocketCodecs;
import io.iridium4j.ws.WebSocketFrame;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * A WebSocket conversation with a peer.
 *
 * <p>Aside from the codec, which is published safely through a volatile field,
 * state is held in a concurrent attribute map, so attribute access is
 * thread-safe.
 */
public final class WebSocketSession extends Session {

  /** WebSocket close status for a normal closure. */
  public static final int NORMAL = 1000;
  /** WebSocket close status for a policy violation. */
  public static final int POLICY_VIOLATION = 1008;
  /** WebSocket close status for an unexpected internal server error. */
  public static final int INTERNAL_ERROR = 1011;

  private final WebSocketConnection connection;
  private final Map<String, Object> attributes = new ConcurrentHashMap<>();
  private final AtomicBoolean closed = new AtomicBoolean(false);
  private volatile WebSocketCodec codec;

  /**
   * Creates a session around a transport connection.
   *
   * @param connection the underlying connection
   */
  public WebSocketSession(final WebSocketConnection connection) {
    this.connection = Objects.requireNonNull(connection, "connection");
  }

  /**
   * Returns the connection id.
   *
   * @return the unique connection id
   */
  public String id() {
    return this.connection.id();
  }

  /**
   * Returns the path this session was opened on.
   *
   * @return the request path
   */
  public String path() {
    return this.connection.path();
  }

  /**
   * Returns the negotiated subprotocol.
   *
   * @return the subprotocol, or {@code null} if none was negotiated
   */
  public String protocol() {
    return this.connection.protocol();
  }

  /**
   * Returns the read-only HTTP upgrade handshake metadata for this session.
   *
   * @return the handshake metadata
   */
  public WebSocketHandshake handshake() {
    return this.connection.handshake();
  }

  /**
   * Reports whether this session has been closed.
   *
   * @return {@code true} if {@link #close()} or {@link #close(int, String)} has been invoked
   */
  public boolean isClosed() {
    return this.closed.get();
  }

  /**
   * Returns the mutable per-session attribute map.
   *
   * <p>The map is thread-safe; attributes are typically used to store
   * authentication or connection state.
   *
   * @return the attribute map
   */
  public Map<String, Object> attributes() {
    return this.attributes;
  }

  /**
   * Returns the codec for this session, selecting one from the negotiated
   * subprotocol on first use.
   *
   * @return the session codec
   */
  public WebSocketCodec codec() {
    WebSocketCodec current = this.codec;
    if (current == null) {
      current = WebSocketCodecs.select(this.connection.protocol());
      this.codec = current;
    }

    return current;
  }

  /**
   * Overrides the session codec.
   *
   * @param codec the codec to use
   * @return this session, for chaining
   */
  public WebSocketSession codec(final WebSocketCodec codec) {
    this.codec = Objects.requireNonNull(codec, "codec");
    return this;
  }

  /**
   * Encodes and sends a message using its {@link io.iridium4j.Message}
   * name.
   *
   * @param message the message to send; must not be {@code null}
   * @throws Exception if encoding or sending fails
   */
  public void send(final Object message) throws Exception {
    if (message == null) {
      throw new IllegalArgumentException("message must not be null");
    }

    this.send(MessageNames.of(message.getClass()), message);
  }

  /**
   * Encodes and sends a message under an explicit wire type.
   *
   * @param type    the wire message type
   * @param message the message to send; must not be {@code null}
   * @throws Exception if encoding or sending fails
   */
  public void send(final String type, final Object message) throws Exception {
    if (message == null) {
      throw new IllegalArgumentException("message must not be null");
    }

    final WebSocketCodec current = this.codec();
    final Result<String, Exception> payload = current.encode(message);
    if (payload.isErr()) {
      throw payload.unwrapErr();
    }

    this.sendText(new WebSocketFrame(type, payload.unwrap()).encode());
  }

  /**
   * Sends a raw text frame without framing.
   *
   * @param text the frame text
   * @throws Exception if sending fails
   */
  public void sendText(final String text) throws Exception {
    this.connection.sendText(text);
  }

  /**
   * Closes the session with {@link #NORMAL} status.
   *
   * @throws Exception if closing fails
   */
  public void close() throws Exception {
    this.close(NORMAL, "");
  }

  /**
   * Closes the session with an explicit status and reason. Subsequent calls on
   * an already-closed session are no-ops.
   *
   * @param status the close status code
   * @param reason the close reason
   * @throws Exception if closing fails
   */
  public void close(final int status, final String reason) throws Exception {
    if (this.closed.compareAndSet(false, true)) {
      this.connection.close(status, reason);
    }
  }
}
