package cc.asylum.iridium.web.webserver;

import cc.asylum.iridium.core.bean.BeanPool;
import cc.asylum.iridium.event.EventBus;
import cc.asylum.iridium.event.ShutdownEvent;
import cc.asylum.iridium.validation.Validation;

import java.util.ServiceLoader;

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
   * Stops the server, publishing a synchronous {@link ShutdownEvent} and
   * draining the {@link EventBus} when present.
   */
  default void stop() {
    BeanPool.instance().find(EventBus.class).ifPresent(bus -> {
      bus.publishSync(new ShutdownEvent());
      bus.stop();
    });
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
   * Reinitializes the bean pool and validation, then reloads the routes.
   */
  static void reload() {
    BeanPool.initialize();
    Validation.reset();
    Validation.initialize();
    load().registerRoutes();
  }

  /**
   * Returns the single {@link WebServer} implementation on the classpath,
   * loading it on first use.
   *
   * @return the loaded server
   * @throws IllegalStateException if no implementation is available
   */
  static WebServer load() {
    return BeanPool.instance().find(WebServer.class).orElseGet(Loaded::server);
  }

  /**
   * Holder for the lazily loaded server implementation.
   */
  final class Loaded {
    private static final WebServer SERVER = ServiceLoader.load(WebServer.class).findFirst()
        .orElseThrow(() -> new IllegalStateException("No WebServer implementation on classpath"));

    private Loaded() {
    }

    private static WebServer server() {
      return SERVER;
    }
  }
}
