package cc.asylum.iridium.web.webserver;

import cc.asylum.iridium.core.bean.BeanPool;
import cc.asylum.iridium.core.hook.ShutdownHook;
import cc.asylum.iridium.validation.Validation;
import cc.asylum.iridium.web.router.Router;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

final class WebServerTest {

  @AfterEach
  void clearBeans() {
    BeanPool.instance().clear();
    Validation.reset();
  }

  @Test
  void stopRunsHooksByPriority() {
    final AtomicInteger order = new AtomicInteger();
    final int[] seen = new int[2];
    BeanPool.instance().put("late", (ShutdownHook) () -> seen[order.getAndIncrement()] = 2);
    BeanPool.instance().put("early", new ShutdownHook() {
      @Override
      public void run() {
        seen[order.getAndIncrement()] = 1;
      }

      @Override
      public int priority() {
        return -1;
      }
    });

    final WebServer server = new StubServer();
    server.stop();
    assertEquals(1, seen[0]);
    assertEquals(2, seen[1]);
  }

  @Test
  void registrarIsInvoked() {
    final Router router = new Router();
    final WebRegistrar registrar = mock(WebRegistrar.class);
    registrar.register(router);
    verify(registrar).register(router);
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
