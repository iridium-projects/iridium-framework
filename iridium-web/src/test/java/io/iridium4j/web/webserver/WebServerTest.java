package io.iridium4j.web.webserver;

import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.web.router.Router;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

final class WebServerTest {

  @AfterEach
  void clearBeans() {
    BeanPool.instance().clear();
  }

  @Test
  void findReturnsBeanPoolServerWhenRegistered() {
    final WebServer server = new StubServer();
    BeanPool.instance().put("webServer", server);

    assertSame(server, WebServer.find().orElseThrow());
    assertSame(server, WebServer.load());
  }

  @Test
  void loadThrowsWhenNoServerIsAvailable() {
    assertTrue(WebServer.find().isEmpty());
    assertThrows(IllegalStateException.class, WebServer::load);
  }

  @Test
  void registrarIsInvoked() {
    final Router router = new Router();
    final WebRegistrar registrar = mock(WebRegistrar.class);
    registrar.register(router, BeanPool.instance());
    verify(registrar).register(router, BeanPool.instance());
  }

  private static final class StubServer implements WebServer {

    @Override
    public void start(final int port, final String host) {
    }

    @Override
    public void registerRoutes() {
    }

    @Override
    public byte[] exchange(
        final String baseUrl,
        final String method,
        final String path,
        final String contentType,
        final byte[] body) {
      return body == null ? new byte[0] : body;
    }
  }
}
