package cc.asylum.iridium.session;

import cc.asylum.iridium.WebSocket;
import cc.asylum.iridium.core.result.Result;
import cc.asylum.iridium.factory.SessionFactory;

/**
 * {@link SessionFactory} that creates {@link WebSocketSession} instances using
 * a {@link WebSocket} client transport.
 */
public final class WebSocketSessionFactory implements SessionFactory<WebSocketSession> {

  private final WebSocket webSocket;
  private final String url;

  /**
   * Creates a factory that connects with the transport's default URL.
   */
  public WebSocketSessionFactory() {
    this(null);
  }

  /**
   * Creates a factory that connects to the given URL using the discovered
   * {@link WebSocket} transport.
   *
   * @param url the server URL
   */
  public WebSocketSessionFactory(final String url) {
    this(WebSocket.load(), url);
  }

  /**
   * Creates a factory using an explicit transport and URL.
   *
   * @param webSocket the client transport
   * @param url the server URL, or {@code null} for the transport default
   */
  public WebSocketSessionFactory(final WebSocket webSocket, final String url) {
    this.webSocket = webSocket;
    this.url = url;
  }

  /**
   * Opens a new session.
   *
   * @return a successful result containing the session, or the connection
   *     failure
   */
  @Override
  public Result<WebSocketSession, Exception> create() {
    return Result.of(() -> webSocket.connect(url));
  }
}
