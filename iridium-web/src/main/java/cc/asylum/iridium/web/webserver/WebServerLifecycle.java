package cc.asylum.iridium.web.webserver;

import cc.asylum.iridium.core.annotation.Internal;
import cc.asylum.iridium.core.component.Component;
import cc.asylum.iridium.core.lifecycle.ApplicationLifecycle;
import cc.asylum.iridium.web.config.WebServerConfig;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;

import java.util.Optional;

/**
 * Starts, stops, and reloads the discovered {@link WebServer} as part of the
 * application lifecycle.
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
    final Optional<WebServer> found = WebServer.find();
    if (found.isEmpty()) {
      log.debug("No WebServer implementation on classpath; skipping web server startup");
      return;
    }

    final WebServer server = found.get();
    final String host = this.config.host();
    final int port = this.config.port();

    server.start(port, host);
    this.registerRoutesOrStop(server);

    this.running = server;
    log.info("Iridium application listening on {}:{}", host, port);
  }

  @Override
  public void stop() {
    final WebServer server = this.running;
    this.running = null;

    if (server == null) {
      return;
    }

    server.stop();
  }

  @Override
  public void reload() {
    final WebServer server = this.running;
    if (server != null) {
      server.registerRoutes();
      return;
    }

    WebServer.find().ifPresent(WebServer::registerRoutes);
  }

  @Override
  public boolean keepAlive() {
    return this.running != null;
  }

  private void registerRoutesOrStop(final WebServer server) {
    try {
      server.registerRoutes();
    } catch (final RuntimeException | Error failure) {
      this.stopQuietly(server, failure);
      throw failure;
    }
  }

  private void stopQuietly(final WebServer server, final Throwable primary) {
    try {
      server.stop();
    } catch (final RuntimeException | Error stopFailure) {
      primary.addSuppressed(stopFailure);
    }
  }
}
