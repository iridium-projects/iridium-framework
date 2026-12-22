package cc.asylum.iridium.web.webserver;

import cc.asylum.iridium.codegen.ServiceProvider;
import cc.asylum.iridium.core.annotation.Internal;
import cc.asylum.iridium.core.config.ConfigLookup;
import cc.asylum.iridium.core.lifecycle.ApplicationLifecycle;
import lombok.extern.slf4j.Slf4j;

import java.util.Optional;

/**
 * Starts, stops, and reloads the discovered {@link WebServer} as part of the
 * application lifecycle.
 */
@Slf4j
@Internal
@ServiceProvider
public final class WebServerLifecycle implements ApplicationLifecycle {

  private static final String HOST_KEY = "iridium.server.host";
  private static final String DEFAULT_HOST = "0.0.0.0";
  private static final String PORT_KEY = "iridium.server.port";
  private static final int DEFAULT_PORT = 8080;

  private volatile WebServer running;

  @Override
  public void start() {
    final Optional<WebServer> found = WebServer.find();
    if (found.isEmpty()) {
      log.debug("No WebServer implementation on classpath; skipping web server startup");
      return;
    }

    final WebServer server = found.get();
    final String host = ConfigLookup.readString(HOST_KEY, DEFAULT_HOST);
    final int port = ConfigLookup.readInt(PORT_KEY, DEFAULT_PORT);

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
