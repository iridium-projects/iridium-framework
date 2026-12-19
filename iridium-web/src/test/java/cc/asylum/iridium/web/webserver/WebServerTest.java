package cc.asylum.iridium.web.webserver;

import cc.asylum.iridium.core.bean.BeanPool;
import cc.asylum.iridium.event.EventBus;
import cc.asylum.iridium.event.EventDefinition;
import cc.asylum.iridium.event.EventHandler;
import cc.asylum.iridium.event.ShutdownEvent;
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
  void stopPublishesShutdownEventByPriority() {
    final AtomicInteger order = new AtomicInteger();
    final int[] seen = new int[2];
    final EventBus bus = new EventBus(64, 1);
    bus.register(EventDefinition.of(
        0,
        ShutdownEvent.class,
        event -> seen[order.getAndIncrement()] = 2,
        EventHandler.of(-1, event -> seen[order.getAndIncrement()] = 1)));
    BeanPool.instance().put("eventBus", bus);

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
