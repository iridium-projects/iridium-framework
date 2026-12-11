package cc.asylum.iridium.session;

import cc.asylum.iridium.Session;
import cc.asylum.iridium.core.result.Result;
import cc.asylum.iridium.ws.MessageNames;
import cc.asylum.iridium.ws.WebSocketCodec;
import cc.asylum.iridium.ws.WebSocketCodecs;
import cc.asylum.iridium.ws.WebSocketFrame;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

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

  private final WebSocketConnection connection;
  private final Map<String, Object> attributes = new ConcurrentHashMap<>();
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
    return connection.id();
  }

  /**
   * Returns the path this session was opened on.
   *
   * @return the request path
   */
  public String path() {
    return connection.path();
  }

  /**
   * Returns the negotiated subprotocol.
   *
   * @return the subprotocol, or {@code null} if none was negotiated
   */
  public String protocol() {
    return connection.protocol();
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
    return attributes;
  }

  /**
   * Returns the codec for this session, selecting one from the negotiated
   * subprotocol on first use.
   *
   * @return the session codec
   */
  public WebSocketCodec codec() {
    WebSocketCodec current = codec;
    if (current == null) {
      current = WebSocketCodecs.select(connection.protocol());
      codec = current;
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
   * Encodes and sends a message using its {@link cc.asylum.iridium.Message}
   * name.
   *
   * @param message the message to send; must not be {@code null}
   * @throws Exception if encoding or sending fails
   */
  public void send(final Object message) throws Exception {
    if (message == null) {
      throw new IllegalArgumentException("message must not be null");
    }

    send(MessageNames.of(message.getClass()), message);
  }

  /**
   * Encodes and sends a message under an explicit wire type.
   *
   * @param type the wire message type
   * @param message the message to send; must not be {@code null}
   * @throws Exception if encoding or sending fails
   */
  public void send(final String type, final Object message) throws Exception {
    if (message == null) {
      throw new IllegalArgumentException("message must not be null");
    }

    final WebSocketCodec current = codec();
    final Result<String, Exception> payload = current.encode(message);
    if (payload.isErr()) {
      throw payload.unwrapErr();
    }

    sendText(new WebSocketFrame(type, payload.unwrap()).encode());
  }

  /**
   * Sends a raw text frame without framing.
   *
   * @param text the frame text
   * @throws Exception if sending fails
   */
  public void sendText(final String text) throws Exception {
    connection.sendText(text);
  }

  /**
   * Closes the session with {@link #NORMAL} status.
   *
   * @throws Exception if closing fails
   */
  public void close() throws Exception {
    close(NORMAL, "");
  }

  /**
   * Closes the session with an explicit status and reason.
   *
   * @param status the close status code
   * @param reason the close reason
   * @throws Exception if closing fails
   */
  public void close(final int status, final String reason) throws Exception {
    connection.close(status, reason);
  }
}
