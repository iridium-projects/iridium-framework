package io.iridium4j.ws.server;

import io.iridium4j.config.WebSocketConfig;
import io.iridium4j.core.annotation.Internal;
import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.component.Component;
import io.iridium4j.core.context.ApplicationContext;
import io.iridium4j.core.lifecycle.ApplicationLifecycle;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;

import java.util.Optional;

/**
 * Starts and stops the discovered {@link WebSocketServer} as part of the
 * application lifecycle, updating {@link WebSocketConfig#port()} with the
 * actual bound TCP port on startup.
 */
@Slf4j
@Internal
@Component
public final class WebSocketServerLifecycle implements ApplicationLifecycle {

  private final WebSocketConfig config;

  private volatile WebSocketServer running;

  /**
   * Creates the lifecycle participant with injected WebSocket configuration.
   *
   * @param config the bound WebSocket configuration
   */
  public WebSocketServerLifecycle(final @NonNull WebSocketConfig config) {
    this.config = config;
  }

  @Override
  public void start() {
    this.start(ApplicationContext.wrap(BeanPool.instance()));
  }

  @Override
  public void start(final ApplicationContext context) {
    final BeanPool pool = context.beans();
    final Optional<WebSocketServer> found = WebSocketServer.find(pool);
    if (found.isEmpty()) {
      log.debug("No WebSocketServer implementation on classpath; skipping WebSocket server startup");
      return;
    }

    final WebSocketServer server = found.get();
    final String host = this.config.host();
    final int port = this.config.configuredPort();

    server.start(port, host, pool);

    this.running = server;
    final int boundPort = server.port() > 0 ? server.port() : port;
    this.config.bindPort(boundPort);
    log.info("Iridium WebSocket server listening on {}:{}", host, boundPort);
  }

  /**
   * Returns the bound local TCP port of the running WebSocket server, or
   * {@code -1} when not running.
   *
   * @return the bound port, or {@code -1}
   */
  public int port() {
    final WebSocketServer server = this.running;
    return server == null ? -1 : server.port();
  }

  @Override
  public void stop() {
    final WebSocketServer server = this.running;
    this.running = null;
    this.config.resetPort();

    if (server == null) {
      return;
    }

    server.stop();
  }

  @Override
  public boolean keepAlive() {
    return this.running != null;
  }
}
