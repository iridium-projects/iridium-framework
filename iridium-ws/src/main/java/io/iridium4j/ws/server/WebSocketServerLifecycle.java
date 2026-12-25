package io.iridium4j.ws.server;

import io.iridium4j.config.WebSocketConfig;
import io.iridium4j.core.annotation.Internal;
import io.iridium4j.core.component.Component;
import io.iridium4j.core.lifecycle.ApplicationLifecycle;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;

import java.util.Optional;

/**
 * Starts and stops the discovered {@link WebSocketServer} as part of the
 * application lifecycle.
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
    final Optional<WebSocketServer> found = WebSocketServer.find();
    if (found.isEmpty()) {
      log.debug("No WebSocketServer implementation on classpath; skipping WebSocket server startup");
      return;
    }

    final WebSocketServer server = found.get();
    final String host = this.config.host();
    final int port = this.config.port();

    server.start(port, host);

    this.running = server;
    log.info("Iridium WebSocket server listening on {}:{}", host, port);
  }

  @Override
  public void stop() {
    final WebSocketServer server = this.running;
    this.running = null;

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
