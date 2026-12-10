package cc.asylum.iridium.web;

import cc.asylum.iridium.core.bean.BeanPool;
import cc.asylum.iridium.core.config.ConfigInitializer;
import cc.asylum.iridium.web.webserver.WebServer;
import lombok.extern.slf4j.Slf4j;

import java.util.ServiceLoader;
import java.util.concurrent.CountDownLatch;

@Slf4j
public final class Iridium {

  private final String host;
  private final int port;

  private Iridium(final String host, final int port) {
    this.host = host;
    this.port = port;
  }

  public static void run(final String host, final int port, final String[] args) {
    Banner.print();

    ServiceLoader.load(ConfigInitializer.class)
      .findFirst()
      .ifPresent(initializer -> initializer.prepare(args));

    new Iridium(host, port).start();
  }

  private void start() {
    BeanPool.initialize();

    final var server = WebServer.load();
    server.start(port, host);
    server.registerRoutes();

    log.info("Iridium application listening on {}:{}", host, port);

    Runtime.getRuntime().addShutdownHook(new Thread(server::stop, "iridium-shutdown"));

    try {
      new CountDownLatch(1).await();
    } catch (final InterruptedException interrupted) {
      Thread.currentThread().interrupt();
    }
  }
}
