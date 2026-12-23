package cc.asylum.iridium.web.webserver;

import cc.asylum.iridium.core.bean.BeanPool;
import cc.asylum.iridium.core.util.ServiceUtils;

import java.util.Optional;

/**
 * Service-provider interface implemented by concrete HTTP servers.
 */
public interface WebServer {

  /**
   * Starts the server.
   *
   * @param port the TCP port to listen on
   * @param host the interface to bind, or {@code null} for the default
   */
  void start(final int port, final String host);

  /**
   * Stops the server and releases its listening resources.
   */
  default void stop() {
  }

  /**
   * Loads the generated routes into the server.
   */
  void registerRoutes();

  /**
   * Performs an outbound HTTP exchange.
   *
   * @param baseUrl the base URL
   * @param method the HTTP method
   * @param path the request path
   * @param contentType the content type, possibly {@code null}
   * @param body the request body, possibly {@code null}
   * @return the response body
   */
  byte[] exchange(
      final String baseUrl,
      final String method,
      final String path,
      final String contentType,
      final byte[] body);

  /**
   * Finds the active {@link WebServer} bean in {@link BeanPool} or the first
   * implementation discovered via {@link ServiceLoader}.
   *
   * @return the discovered server, or empty when none is available
   */
  static Optional<WebServer> find() {
    final Optional<WebServer> bean = BeanPool.instance().find(WebServer.class);
    return bean.isPresent() ? bean : Loaded.SERVER;
  }

  /**
   * Returns the single {@link WebServer} implementation on the classpath,
   * loading it on first use.
   *
   * @return the loaded server
   * @throws IllegalStateException if no implementation is available
   */
  static WebServer load() {
    return find().orElseThrow(() -> new IllegalStateException("No WebServer implementation on classpath"));
  }

  /**
   * Holder for the lazily loaded server implementation.
   */
  final class Loaded {
    private static final Optional<WebServer> SERVER = ServiceUtils.findFirst(WebServer.class);

    private Loaded() {
    }
  }
}
