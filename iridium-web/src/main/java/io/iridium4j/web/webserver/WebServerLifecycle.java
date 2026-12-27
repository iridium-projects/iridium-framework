package io.iridium4j.web.webserver;

import io.iridium4j.core.annotation.Internal;
import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.component.Component;
import io.iridium4j.core.context.ApplicationContext;
import io.iridium4j.core.lifecycle.ApplicationLifecycle;
import io.iridium4j.web.config.WebServerConfig;
import io.iridium4j.web.middleware.MiddlewareHandler;
import io.iridium4j.web.router.Router;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Starts, stops, and reloads the discovered {@link WebServer} as part of the
 * application lifecycle, updating {@link WebServerConfig#port()} with the
 * actual bound TCP port on startup.
 */
@Slf4j
@Internal
@Component
public final class WebServerLifecycle implements ApplicationLifecycle {

  private final WebServerConfig config;

  private volatile WebServer running;

  /**
   * Creates the lifecycle participant with injected server configuration.
   *
   * @param config the bound web server configuration
   */
  public WebServerLifecycle(final @NonNull WebServerConfig config) {
    this.config = config;
  }

  @Override
  public void start() {
    this.start(ApplicationContext.wrap(BeanPool.instance()));
  }

  @Override
  public void start(final ApplicationContext context) {
    final BeanPool pool = context.beans();
    final Optional<WebServer> found = WebServer.find(pool);
    if (found.isEmpty()) {
      log.debug("No WebServer implementation on classpath; skipping web server startup");
      return;
    }

    final WebServer server = found.get();
    final String host = this.config.host();
    final int port = this.config.configuredPort();

    server.registerRoutes(pool);
    server.start(port, host);

    this.running = server;
    final int boundPort = server.port() > 0 ? server.port() : port;
    this.config.bindPort(boundPort);
    log.info("Iridium application listening on {}:{}", host, boundPort);
    this.logRouterSummary(pool);
  }

  private void logRouterSummary(final BeanPool pool) {
    pool.find(Router.class).ifPresent(router -> {
      final int routeCount = router.getRoutes().size();
      final List<MiddlewareHandler> middlewares = router.middlewares();
      final String chain = middlewares.isEmpty()
        ? "(none)"
        : middlewares.stream()
          .map(handler -> {
            final String simple = handler.getClass().getSimpleName();
            return simple.isEmpty() ? handler.getClass().getName() : simple;
          })
          .collect(Collectors.joining(" -> "));
      log.info("Active HTTP router: {} route(s), middleware chain: {}", routeCount, chain);
    });
  }

  /**
   * Returns the bound local TCP port of the running server, or {@code -1} when
   * not running.
   *
   * @return the bound port, or {@code -1}
   */
  public int port() {
    final WebServer server = this.running;
    return server == null ? -1 : server.port();
  }

  @Override
  public void stop() {
    final WebServer server = this.running;
    this.running = null;
    this.config.resetPort();

    if (server == null) {
      return;
    }

    server.stop();
  }

  @Override
  public void reload() {
    this.reload(ApplicationContext.wrap(BeanPool.instance()));
  }

  @Override
  public void reload(final ApplicationContext context) {
    final BeanPool pool = context.beans();
    final WebServer server = this.running;
    if (server != null) {
      server.registerRoutes(pool);
      return;
    }

    WebServer.find(pool).ifPresent(found -> found.registerRoutes(pool));
  }

  @Override
  public boolean keepAlive() {
    return this.running != null;
  }
}
