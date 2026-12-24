package cc.asylum.iridium.ws.server;

import cc.asylum.iridium.config.WebSocketConfig;
import cc.asylum.iridium.core.bean.BeanPool;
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
import static org.mockito.Mockito.verify;

final class WebSocketServerLifecycleTest {

  @Test
  void startsAndStopsDiscoveredServer() {
    final WebSocketServer server = mock(WebSocketServer.class);
    final WebSocketConfig config = new WebSocketConfig("127.0.0.1", 9091, 65_536, null);
    final WebSocketServerLifecycle lifecycle = new WebSocketServerLifecycle(config);

    try (MockedStatic<WebSocketServer> servers = mockStatic(WebSocketServer.class)) {
      servers.when(WebSocketServer::find).thenReturn(Optional.of(server));

      lifecycle.start();
      assertTrue(lifecycle.keepAlive());
      verify(server).start(9091, "127.0.0.1");

      lifecycle.stop();
      assertFalse(lifecycle.keepAlive());
      verify(server).stop();
    }
  }

  @Test
  void skipsWhenNoServerIsAvailable() {
    final WebSocketServerLifecycle lifecycle = new WebSocketServerLifecycle(WebSocketConfig.defaults());

    try (MockedStatic<WebSocketServer> servers = mockStatic(WebSocketServer.class)) {
      servers.when(WebSocketServer::find).thenReturn(Optional.empty());

      lifecycle.start();
      assertFalse(lifecycle.keepAlive());
      lifecycle.stop();
    }
  }

  @Test
  void rethrowsServerStartFailure() {
    final IllegalStateException cause = new IllegalStateException("bind");
    final WebSocketServer server = mock(WebSocketServer.class);
    doThrow(cause).when(server).start(8081, "0.0.0.0");
    final WebSocketServerLifecycle lifecycle = new WebSocketServerLifecycle(WebSocketConfig.defaults());

    try (MockedStatic<WebSocketServer> servers = mockStatic(WebSocketServer.class)) {
      servers.when(WebSocketServer::find).thenReturn(Optional.of(server));

      final IllegalStateException failure = assertThrows(IllegalStateException.class, lifecycle::start);
      assertSame(cause, failure);
      assertFalse(lifecycle.keepAlive());
    }
  }

  @Test
  void findPrefersBeanPoolOverServiceLoader() {
    final WebSocketServer bean = mock(WebSocketServer.class);
    BeanPool.instance().put("wsServer", bean);
    try {
      assertTrue(WebSocketServer.find().isPresent());
      assertSame(bean, WebSocketServer.find().orElseThrow());
      assertSame(bean, WebSocketServer.load());
    } finally {
      BeanPool.instance().clear();
    }
  }
}
