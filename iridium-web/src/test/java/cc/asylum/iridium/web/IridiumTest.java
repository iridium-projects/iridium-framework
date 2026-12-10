package cc.asylum.iridium.web;

import cc.asylum.iridium.core.bean.BeanPool;
import cc.asylum.iridium.web.support.RecordingConfigInitializer;
import cc.asylum.iridium.web.webserver.WebServer;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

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
  void preparesConfigAndStartsServer() throws Exception {
    final WebServer server = mock(WebServer.class);
    final String[] args = {"--port=1"};
    RecordingConfigInitializer.seen = null;

    final Thread runner = new Thread(() -> {
      try (MockedStatic<Banner> banner = mockStatic(Banner.class);
           MockedStatic<BeanPool> pool = mockStatic(BeanPool.class);
           MockedStatic<WebServer> servers = mockStatic(WebServer.class)) {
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

    assertSame(args, RecordingConfigInitializer.seen);
    verify(server).start(9, "127.0.0.1");
    verify(server).registerRoutes();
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
