package cc.asylum.iridium.web.webserver;

import cc.asylum.iridium.core.config.ConfigLookup;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

final class WebServerLifecycleTest {

  @Test
  void startsReloadsAndStopsDiscoveredServer() {
    final WebServer server = mock(WebServer.class);
    final WebServerLifecycle lifecycle = new WebServerLifecycle();

    try (MockedStatic<WebServer> servers = mockStatic(WebServer.class);
         MockedStatic<ConfigLookup> config = mockStatic(ConfigLookup.class)) {
      servers.when(WebServer::find).thenReturn(Optional.of(server));
      config.when(() -> ConfigLookup.readString("iridium.server.host", "0.0.0.0")).thenReturn("127.0.0.1");
      config.when(() -> ConfigLookup.readInt("iridium.server.port", 8080)).thenReturn(9090);

      lifecycle.start();
      assertTrue(lifecycle.keepAlive());
      verify(server).start(9090, "127.0.0.1");
      verify(server).registerRoutes();

      lifecycle.reload();
      verify(server, times(2)).registerRoutes();

      lifecycle.stop();
      assertFalse(lifecycle.keepAlive());
      verify(server).stop();
    }
  }

  @Test
  void skipsWhenNoServerIsAvailable() {
    final WebServerLifecycle lifecycle = new WebServerLifecycle();

    try (MockedStatic<WebServer> servers = mockStatic(WebServer.class)) {
      servers.when(WebServer::find).thenReturn(Optional.empty());

      lifecycle.start();
      assertFalse(lifecycle.keepAlive());
      lifecycle.reload();
      lifecycle.stop();
    }
  }

  @Test
  void rethrowsServerStartFailure() {
    final IllegalStateException cause = new IllegalStateException("bind");
    final WebServer server = mock(WebServer.class);
    doThrow(cause).when(server).start(8080, "0.0.0.0");
    final WebServerLifecycle lifecycle = new WebServerLifecycle();

    try (MockedStatic<WebServer> servers = mockStatic(WebServer.class);
         MockedStatic<ConfigLookup> config = mockStatic(ConfigLookup.class)) {
      servers.when(WebServer::find).thenReturn(Optional.of(server));
      config.when(() -> ConfigLookup.readString("iridium.server.host", "0.0.0.0")).thenReturn("0.0.0.0");
      config.when(() -> ConfigLookup.readInt("iridium.server.port", 8080)).thenReturn(8080);

      final IllegalStateException failure = assertThrows(IllegalStateException.class, lifecycle::start);
      assertSame(cause, failure);
      assertFalse(lifecycle.keepAlive());
    }
  }

  @Test
  void stopsServerAndRethrowsRouteRegistrationFailure() {
    final IllegalStateException cause = new IllegalStateException("routes");
    final WebServer server = mock(WebServer.class);
    doThrow(cause).when(server).registerRoutes();
    final WebServerLifecycle lifecycle = new WebServerLifecycle();

    try (MockedStatic<WebServer> servers = mockStatic(WebServer.class);
         MockedStatic<ConfigLookup> config = mockStatic(ConfigLookup.class)) {
      servers.when(WebServer::find).thenReturn(Optional.of(server));
      config.when(() -> ConfigLookup.readString("iridium.server.host", "0.0.0.0")).thenReturn("0.0.0.0");
      config.when(() -> ConfigLookup.readInt("iridium.server.port", 8080)).thenReturn(8080);

      final IllegalStateException failure = assertThrows(IllegalStateException.class, lifecycle::start);
      assertSame(cause, failure);
      verify(server).stop();
      assertFalse(lifecycle.keepAlive());
    }
  }
}
