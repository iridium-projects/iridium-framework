package io.iridium4j.web.webserver;

import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.context.ApplicationContext;
import io.iridium4j.web.config.WebServerConfig;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

final class WebServerLifecycleTest {

  @Test
  void startsReloadsAndStopsServerThroughApplicationContext() {
    final WebServer server = mock(WebServer.class);
    when(server.port()).thenReturn(45678);

    final WebServerLifecycle lifecycle;
    final WebServerConfig config;
    try (ApplicationContext context = ApplicationContext.builder()
        .property("iridium.server.host", "127.0.0.1")
        .property("iridium.server.port", "0")
        .override(WebServer.class, server)
        .start()) {
      lifecycle = context.get(WebServerLifecycle.class);
      config = context.get(WebServerConfig.class);

      assertTrue(lifecycle.keepAlive());
      assertEquals(45678, lifecycle.port());
      assertEquals(45678, config.port());
      assertEquals(0, config.configuredPort());
      assertEquals("http://127.0.0.1:45678", config.baseUrl());

      final InOrder order = inOrder(server);
      order.verify(server).registerRoutes(context.beans());
      order.verify(server).start(0, "127.0.0.1");

      context.reload();
      verify(server, times(2)).registerRoutes(context.beans());
    }

    assertFalse(lifecycle.keepAlive());
    assertEquals(-1, lifecycle.port());
    assertEquals(0, config.port());
    verify(server).stop();
  }

  @Test
  void skipsWhenNoServerIsAvailable() {
    try (ApplicationContext context = ApplicationContext.builder().start()) {
      final WebServerLifecycle lifecycle = context.get(WebServerLifecycle.class);
      assertFalse(lifecycle.keepAlive());
      assertEquals(-1, lifecycle.port());
      context.reload();
    }
  }

  @Test
  void rethrowsServerStartFailure() {
    final IllegalStateException cause = new IllegalStateException("bind");
    final WebServer server = mock(WebServer.class);
    doThrow(cause).when(server).start(8080, "0.0.0.0");

    final IllegalStateException failure = assertThrows(
        IllegalStateException.class,
        () -> ApplicationContext.builder().override(WebServer.class, server).start());
    assertSame(cause, failure);
  }

  @Test
  void rethrowsRouteRegistrationFailureBeforeStartingServer() {
    final IllegalStateException cause = new IllegalStateException("routes");
    final WebServer server = mock(WebServer.class);
    doThrow(cause).when(server).registerRoutes(any(BeanPool.class));

    final IllegalStateException failure = assertThrows(
        IllegalStateException.class,
        () -> ApplicationContext.builder().override(WebServer.class, server).start());
    assertSame(cause, failure);
    verify(server, never()).start(anyInt(), any());
  }

  @Test
  void zeroArgStartAndReloadDelegateToGlobalBeanPool() {
    final WebServer server = mock(WebServer.class);
    when(server.port()).thenReturn(9099);
    final WebServerConfig config = new WebServerConfig("127.0.0.1", 0, false);
    final WebServerLifecycle lifecycle = new WebServerLifecycle(config);

    BeanPool.instance().put("webServer", server);
    try {
      lifecycle.start();
      assertTrue(lifecycle.keepAlive());
      assertEquals(9099, config.port());

      lifecycle.reload();
      verify(server, times(2)).registerRoutes(BeanPool.instance());

      lifecycle.stop();
      assertFalse(lifecycle.keepAlive());
      assertEquals(0, config.port());
      verify(server).stop();
    } finally {
      BeanPool.instance().clear();
    }
  }
}
