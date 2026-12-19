package cc.asylum.iridium.web;

import cc.asylum.iridium.core.bean.BeanPool;
import cc.asylum.iridium.core.config.ConfigInitializer;
import cc.asylum.iridium.event.EventBus;
import cc.asylum.iridium.event.StartupEvent;
import cc.asylum.iridium.web.webserver.WebServer;
import lombok.extern.slf4j.Slf4j;

import java.util.ServiceLoader;
import java.util.concurrent.CountDownLatch;

/**
 * Application entry point that boots configuration, the bean pool and the web
 * server, then blocks until the process is shut down.
 */
@Slf4j
public final class Iridium {

  private final String host;
  private final int port;

  private Iridium(final String host, final int port) {
    this.host = host;
    this.port = port;
  }

  /**
   * Starts the application after preparing configuration with the given
   * arguments.
   *
   * @param host the interface to bind, or {@code null} for the server default
   * @param port the TCP port to listen on
   * @param args command-line arguments passed to the config initializer
   */
  public static void run(final String host, final int port, final String[] args) {
    Banner.print();

//    ServiceLoader.load(ConfigInitializer.class)
//      .findFirst()
//      .ifPresent(initializer -> initializer.prepare(args));

    new Iridium(host, port).start();
  }

  private void start() {
    BeanPool.initialize();

    final var server = WebServer.load();
    server.start(port, host);
    server.registerRoutes();

    BeanPool.instance().find(EventBus.class)
        .ifPresent(bus -> bus.publishSync(new StartupEvent()));

    log.info("Iridium application listening on {}:{}", host, port);

    Runtime.getRuntime().addShutdownHook(new Thread(server::stop, "iridium-shutdown"));

    try {
      new CountDownLatch(1).await();
    } catch (final InterruptedException interrupted) {
      Thread.currentThread().interrupt();
    }
  }
}
