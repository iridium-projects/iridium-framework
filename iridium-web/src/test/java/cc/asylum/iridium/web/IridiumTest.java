package cc.asylum.iridium.web;

import cc.asylum.iridium.core.bean.BeanPool;
import cc.asylum.iridium.event.EventBus;
import cc.asylum.iridium.event.EventDefinition;
import cc.asylum.iridium.event.StartupEvent;
import cc.asylum.iridium.web.webserver.WebServer;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

final class IridiumTest {

  @Test
  void startsServerAndRegistersRoutes() throws Exception {
    final WebServer server = mock(WebServer.class);
    final BeanPool beanPool = mock(BeanPool.class);
    final EventBus bus = new EventBus(64, 1);
    final AtomicBoolean started = new AtomicBoolean();
    bus.register(EventDefinition.of(0, StartupEvent.class, event -> started.set(true)));
    when(beanPool.find(EventBus.class)).thenReturn(Optional.of(bus));
    final String[] args = {"--port=1"};

    final Thread runner = new Thread(() -> {
      try (MockedStatic<Banner> banner = mockStatic(Banner.class);
           MockedStatic<BeanPool> pool = mockStatic(BeanPool.class);
           MockedStatic<WebServer> servers = mockStatic(WebServer.class)) {
        pool.when(BeanPool::instance).thenReturn(beanPool);
        servers.when(WebServer::load).thenReturn(server);
        Iridium.run("127.0.0.1", 9, args);
      }
    });
    runner.start();
    Thread.sleep(200);
    assertTrue(runner.isAlive());
    runner.interrupt();
    runner.join(2000);
    assertTrue(!runner.isAlive());

    verify(server).start(9, "127.0.0.1");
    verify(server).registerRoutes();
    assertTrue(started.get());
  }

  @Test
  void rethrowsServerStartFailure() {
    final IllegalStateException cause = new IllegalStateException("bind");
    final WebServer server = mock(WebServer.class);
    doThrow(cause).when(server).start(8080, "0.0.0.0");

    try (MockedStatic<Banner> banner = mockStatic(Banner.class);
         MockedStatic<BeanPool> pool = mockStatic(BeanPool.class);
         MockedStatic<WebServer> servers = mockStatic(WebServer.class)) {
      servers.when(WebServer::load).thenReturn(server);

      final IllegalStateException failure = assertThrows(
          IllegalStateException.class,
          () -> Iridium.run("0.0.0.0", 8080, new String[0]));
      assertSame(cause, failure);
    }
  }

  @Test
  void rethrowsRouteRegistrationFailure() {
    final IllegalStateException cause = new IllegalStateException("routes");
    final WebServer server = mock(WebServer.class);
    doThrow(cause).when(server).registerRoutes();

    try (MockedStatic<Banner> banner = mockStatic(Banner.class);
         MockedStatic<BeanPool> pool = mockStatic(BeanPool.class);
         MockedStatic<WebServer> servers = mockStatic(WebServer.class)) {
      servers.when(WebServer::load).thenReturn(server);

      final IllegalStateException failure = assertThrows(
          IllegalStateException.class,
          () -> Iridium.run("0.0.0.0", 8080, new String[0]));
      assertSame(cause, failure);
    }
  }
}
