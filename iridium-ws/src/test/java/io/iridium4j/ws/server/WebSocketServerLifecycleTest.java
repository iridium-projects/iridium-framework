package io.iridium4j.ws.server;

import io.iridium4j.config.WebSocketConfig;
import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.context.ApplicationContext;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

final class WebSocketServerLifecycleTest {

  @Test
  void startsAndStopsServerThroughApplicationContext() {
    final WebSocketServer server = mock(WebSocketServer.class);
    when(server.port()).thenReturn(45679);

    final WebSocketServerLifecycle lifecycle;
    final WebSocketConfig config;
    try (ApplicationContext context = ApplicationContext.builder()
        .property("iridium.ws.host", "127.0.0.1")
        .property("iridium.ws.port", "0")
        .override(WebSocketServer.class, server)
        .start()) {
      lifecycle = context.get(WebSocketServerLifecycle.class);
      config = context.get(WebSocketConfig.class);

      assertTrue(lifecycle.keepAlive());
      assertEquals(45679, lifecycle.port());
      assertEquals(45679, config.port());
      assertEquals(0, config.configuredPort());
      assertEquals("ws://127.0.0.1:45679", config.baseUrl());
      verify(server).start(0, "127.0.0.1", context.beans());
    }

    assertFalse(lifecycle.keepAlive());
    assertEquals(-1, lifecycle.port());
    assertEquals(0, config.port());
    verify(server).stop();
  }

  @Test
  void skipsWhenNoServerIsAvailable() {
    try (ApplicationContext context = ApplicationContext.builder().start()) {
      final WebSocketServerLifecycle lifecycle = context.get(WebSocketServerLifecycle.class);
      assertFalse(lifecycle.keepAlive());
      assertEquals(-1, lifecycle.port());
    }
  }

  @Test
  void rethrowsServerStartFailure() {
    final IllegalStateException cause = new IllegalStateException("bind");
    final WebSocketServer server = mock(WebSocketServer.class);
    doThrow(cause).when(server).start(eq(8081), eq("0.0.0.0"), any(BeanPool.class));

    final IllegalStateException failure = assertThrows(
        IllegalStateException.class,
        () -> ApplicationContext.builder().override(WebSocketServer.class, server).start());
    assertSame(cause, failure);
  }

  @Test
  void zeroArgStartDelegatesToGlobalBeanPoolAndFindPrefersBeanPool() {
    final WebSocketServer bean = mock(WebSocketServer.class);
    when(bean.port()).thenReturn(45680);
    final WebSocketConfig config = new WebSocketConfig("127.0.0.1", 0, 65_536, null);
    final WebSocketServerLifecycle lifecycle = new WebSocketServerLifecycle(config);

    BeanPool.instance().put("wsServer", bean);
    try {
      assertTrue(WebSocketServer.find().isPresent());
      assertTrue(WebSocketServer.isPresent(BeanPool.instance()));
      assertSame(bean, WebSocketServer.find().orElseThrow());
      assertSame(bean, WebSocketServer.load());

      lifecycle.start();
      assertTrue(lifecycle.keepAlive());
      assertEquals(45680, config.port());
      verify(bean).start(0, "127.0.0.1", BeanPool.instance());

      lifecycle.stop();
      assertFalse(lifecycle.keepAlive());
      assertEquals(0, config.port());
      verify(bean).stop();
    } finally {
      BeanPool.instance().clear();
    }
  }
}
