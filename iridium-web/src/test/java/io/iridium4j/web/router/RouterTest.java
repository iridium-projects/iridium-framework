package io.iridium4j.web.router;

import io.iridium4j.web.middleware.MiddlewareHandler;
import io.iridium4j.web.response.Response;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class RouterTest {

  @Test
  void exactRouteDispatchesWithoutReadingBody() throws Exception {
    final Router router = new Router();
    final AtomicReference<Request> seen = new AtomicReference<>();
    router.register("get", "/users", request -> {
      seen.set(request);
      return Response.ok("listed");
    });

    final Request request = new Request("GET", "/users", Map.of(), Map.of(), Map.of(), null);
    final Response<?> response = router.dispatch(request);

    assertEquals(200, response.status());
    assertEquals("listed", response.body());
    assertSame(request, seen.get());
    assertFalse(router.readsBody("GET", "/users"));
    assertEquals(1, router.getRoutes().size());
  }

  @Test
  void variableRouteCapturesAndSkipsExactEntries() throws Exception {
    final Router router = new Router();
    router.register("POST", "/static", request -> Response.ok("static"));
    router.register("post", "items/{id}/edit", request -> Response.ok(request.pathVariable("id")));

    final Response<?> matched = router.dispatch(request("POST", "/items/9/edit", new String[] {"", "items", "9", "edit"}));
    assertEquals("9", matched.body());

    final Response<?> missing = router.dispatch(request("POST", "/items/9", null));
    assertEquals(404, missing.status());
    assertNull(missing.body());
  }

  @Test
  void unknownMethodAndQueryStripping() throws Exception {
    final Router router = new Router();
    router.register("PUT", "/files/{name}", request -> Response.ok(request.pathVariable("name")));

    assertEquals(404, router.dispatch(request("DELETE", "/files/a", null)).status());

    final Response<?> matched = router.dispatch(request("put", "/files/a?download=1", null));
    assertEquals("a", matched.body());
    assertFalse(router.readsBody("PUT", null));
    assertFalse(router.readsBody("PUT", "/files/a?x=1"));
  }

  @Test
  void readsBodyFromInputAndClosesStream() throws Exception {
    final Router router = new Router();
    router.register("POST", "/echo", new Handler() {
      @Override
      public Response<?> handle(final Request request) {
        return Response.ok(request.body());
      }

      @Override
      public boolean readsBody() {
        return true;
      }
    });

    assertTrue(router.readsBody("post", "/echo?x=1"));
    final TrackingStream input = new TrackingStream("payload".getBytes());
    final Request request = new Request(
      "POST",
      "/echo",
      Request.split("/echo"),
      Map.of(),
      Map.of(),
      () -> input);

    final Response<?> response = router.dispatch(request);
    assertArrayEquals("payload".getBytes(), (byte[]) response.body());
    assertTrue(input.closed);
  }

  @Test
  void readsEmptyBodyWhenInputMissingAndKeepsExistingBody() throws Exception {
    final Router router = new Router();
    router.register("PATCH", "/raw", new Handler() {
      @Override
      public Response<?> handle(final Request request) {
        return Response.ok(request.body());
      }

      @Override
      public boolean readsBody() {
        return true;
      }
    });

    final Response<?> empty = router.dispatch(new Request(
      "PATCH",
      "/raw",
      Request.split("/raw"),
      Map.of(),
      Map.of(),
      () -> null));
    assertEquals(0, ((byte[]) empty.body()).length);

    final byte[] existing = {1, 2};
    final Response<?> kept = router.dispatch(new Request("PATCH", "/raw", Map.of(), Map.of(), Map.of(), existing));
    assertSame(existing, kept.body());
  }

  @Test
  void blockingMetadataAndBlockingMiddlewareRequireOffload() {
    final Router router = new Router();
    router.register("GET", "/fast", request -> Response.ok("fast"));
    router.register("GET", "/slow", new Handler() {
      @Override
      public Response<?> handle(final Request request) {
        return Response.ok("slow");
      }

      @Override
      public boolean blocking() {
        return true;
      }
    });
    router.register("GET", "/items/{id}", new Handler() {
      @Override
      public Response<?> handle(final Request request) {
        return Response.ok(request.pathVariable("id"));
      }

      @Override
      public boolean blocking() {
        return true;
      }
    });
    router.register("POST", "/things/{id}", new Handler() {
      @Override
      public Response<?> handle(final Request request) {
        return Response.ok("thing");
      }

      @Override
      public boolean readsBody() {
        return true;
      }
    });

    assertFalse(router.requiresOffload("GET", "/fast"));
    assertTrue(router.requiresOffload("GET", "/slow"));
    assertTrue(router.requiresOffload("GET", "/items/42"));
    assertFalse(router.requiresOffload("GET", "/missing"));
    assertTrue(router.requiresOffload("POST", "/things/9"));
    assertTrue(router.readsBody("POST", "/things/9"));

    router.use((request, next) -> next.proceed(), 0);
    assertFalse(router.requiresOffload("GET", "/fast"));

    final Router blocking = new Router();
    blocking.register("GET", "/fast", request -> Response.ok("fast"));
    blocking.use((request, next) -> next.proceed(), true, 0);
    assertTrue(blocking.requiresOffload("GET", "/fast"));

    final Router blockingByMethod = new Router();
    blockingByMethod.register("GET", "/fast", request -> Response.ok("fast"));
    blockingByMethod.use(new MiddlewareHandler() {
      @Override
      public Response<?> handle(final Request request, final Next next) throws Exception {
        return next.proceed();
      }

      @Override
      public boolean blocking() {
        return true;
      }
    }, 0);
    assertTrue(blockingByMethod.requiresOffload("GET", "/fast"));
  }

  @Test
  void middlewareRunsInPriorityOrderAndCanShortCircuit() throws Exception {
    final Router router = new Router();
    final List<String> order = new ArrayList<>();
    router.use((request, next) -> {
      order.add("late");
      return next.proceed();
    }, 0);
    router.use((request, next) -> {
      order.add("early");
      return next.proceed();
    }, -10);
    router.register("GET", "/chain", request -> {
      order.add("handler");
      return Response.ok("done");
    });

    assertEquals("done", router.dispatch(request("GET", "/chain", null)).body());
    assertEquals(List.of("early", "late", "handler"), order);

    router.use((request, next) -> Response.status(401).build(), 0);
    final Response<?> blocked = router.dispatch(request("GET", "/chain", null));
    assertEquals(401, blocked.status());
  }

  @Test
  void handlerExceptionPropagates() {
    final Router router = new Router();
    router.register("GET", "/boom", request -> {
      throw new IllegalStateException("nope");
    });

    final IllegalStateException error = assertThrows(
      IllegalStateException.class,
      () -> router.dispatch(request("GET", "/boom", null)));
    assertEquals("nope", error.getMessage());
  }

  @Test
  void loadReadsServiceRegistrars() {
    final Router router = Router.load();
    assertTrue(router.getRoutes().stream().anyMatch(route -> "GET".equals(route.method()) && "/loaded".equals(route.path())));
  }

  private static Request request(final String method, final String path, final String[] segments) {
    return new Request(method, path, segments, Map.of(), Map.of(), () -> null);
  }

  private static final class TrackingStream extends ByteArrayInputStream {

    private boolean closed;

    private TrackingStream(final byte[] buf) {
      super(buf);
    }

    @Override
    public void close() throws IOException {
      closed = true;
      super.close();
    }
  }
}
