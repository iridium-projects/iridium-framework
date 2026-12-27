package io.iridium4j.web.router;

import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.web.middleware.MiddlewareHandler;
import io.iridium4j.web.response.Response;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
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
    assertEquals("/users", seen.get().path());
    assertEquals("/users", seen.get().rawPath());
    assertTrue(seen.get().matchedRoute().isPresent());
    assertEquals("GET /users", seen.get().matchedRoute().orElseThrow().signature());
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
  void httpMethodsMatchCaseSensitivelyAndQueryIsStripped() throws Exception {
    final Router router = new Router();
    router.register("PUT", "/files/{name}", request -> Response.ok(request.pathVariable("name")));

    assertEquals(404, router.dispatch(request("DELETE", "/files/a", null)).status());
    assertEquals(404, router.dispatch(request("put", "/files/a?download=1", null)).status());
    assertEquals(404, router.dispatch(request("Put", "/files/a", null)).status());
    assertEquals(404, router.dispatch(request(null, "/files/a", null)).status());

    final Response<?> matched = router.dispatch(request("PUT", "/files/a?download=1", null));
    assertEquals(200, matched.status());
    assertEquals("a", matched.body());
    assertFalse(router.readsBody("PUT", null));
    assertFalse(router.readsBody("PUT", "/files/a?x=1"));
    assertFalse(router.readsBody(null, "/files/a"));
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

    assertTrue(router.readsBody("POST", "/echo?x=1"));
    assertFalse(router.readsBody("post", "/echo?x=1"));
    final TrackingStream input = new TrackingStream("payload".getBytes());
    final Request request = new Request(
      "POST",
      "/echo",
      Request.split("/echo"),
      Map.of(),
      Map.of(),
      () -> input
    );

    final Response<?> response = router.dispatch(request);
    assertArrayEquals("payload".getBytes(), (byte[]) response.body());
    assertTrue(input.closed);
  }

  @Test
  void shortCircuitingMiddlewareDoesNotReadRequestBody() throws Exception {
    final Router router = new Router();
    final AtomicBoolean inputOpened = new AtomicBoolean(false);
    router.use((request, next) -> Response.status(401).body("Unauthorized"), -100);
    router.register("POST", "/upload", new Handler() {
      @Override
      public Response<?> handle(final Request request) {
        return Response.ok(request.body());
      }

      @Override
      public boolean readsBody() {
        return true;
      }
    });

    final Request request = new Request(
      "POST",
      "/upload",
      Request.split("/upload"),
      Map.of(),
      Map.of(),
      () -> {
        inputOpened.set(true);
        return new ByteArrayInputStream("secret".getBytes());
      }
    );

    final Response<?> response = router.dispatch(request);
    assertEquals(401, response.status());
    assertFalse(inputOpened.get(), "short-circuiting middleware must not trigger body reading");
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
      () -> null
    ));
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
    assertFalse(router.requiresOffload("GET", "/users/%2e%2e/admin"));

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
  void middlewareRunsInPriorityOrderAndWrapsUnmatched404Requests() throws Exception {
    final Router router = new Router();
    final List<String> order = new ArrayList<>();
    final AtomicReference<Optional<Route>> seenRoute = new AtomicReference<>();

    router.use((request, next) -> {
      order.add("late");
      seenRoute.set(request.matchedRoute());
      return next.proceed().withHeader("X-Wrapped", "yes");
    }, 0);
    router.use((request, next) -> {
      order.add("early");
      return next.proceed();
    }, -10);
    router.register("GET", "/chain", request -> {
      order.add("handler");
      return Response.ok("done");
    });

    final Response<?> ok = router.dispatch(request("GET", "/chain", null));
    assertEquals("done", ok.body());
    assertEquals("yes", ok.header("X-Wrapped"));
    assertEquals(List.of("early", "late", "handler"), order);
    assertTrue(seenRoute.get().isPresent());

    order.clear();
    final Response<?> missing = router.dispatch(request("GET", "/does-not-exist", null));
    assertEquals(404, missing.status());
    assertEquals("yes", missing.header("X-Wrapped"));
    assertEquals(List.of("early", "late"), order);
    assertTrue(seenRoute.get().isEmpty());

    router.use((request, next) -> Response.status(401).build(), -20);
    assertEquals(401, router.dispatch(request("GET", "/chain", null)).status());
    assertEquals(401, router.dispatch(request("GET", "/does-not-exist", null)).status());
  }

  @Test
  void decodesPercentEncodedPathSegmentsAndRejectsUnsafePaths() throws Exception {
    final Router router = new Router();
    final AtomicReference<String> middlewarePath = new AtomicReference<>();
    final AtomicReference<String> middlewareRawPath = new AtomicReference<>();

    router.use((request, next) -> {
      middlewarePath.set(request.path());
      middlewareRawPath.set(request.rawPath());
      return next.proceed();
    }, 0);
    router.register("GET", "/users/{name}", request -> Response.ok(request.pathVariable("name")));
    router.register("GET", "/admin", request -> Response.ok("secret"));

    final Response<?> space = router.dispatch(request("GET", "/users/bob%20smith", null));
    assertEquals(200, space.status());
    assertEquals("bob smith", space.body());
    assertEquals("/users/bob smith", middlewarePath.get());
    assertEquals("/users/bob%20smith", middlewareRawPath.get());

    final Response<?> utf8 = router.dispatch(request("GET", "/users/Ren%C3%A9", null));
    assertEquals(200, utf8.status());
    assertEquals("René", utf8.body());

    final Response<?> encodedPrefix = router.dispatch(request("GET", "/%61dmin", null));
    assertEquals(200, encodedPrefix.status());
    assertEquals("/admin", middlewarePath.get());

    assertEquals(400, router.dispatch(request("GET", "/users/a%2Fb", null)).status());
    assertEquals(400, router.dispatch(request("GET", "/users/a%00b", null)).status());
    assertEquals(400, router.dispatch(request("GET", "/users/%2e%2e", null)).status());
    assertEquals(400, router.dispatch(request("GET", "/users/%ZZ", null)).status());
    assertEquals(400, router.dispatch(request("GET", "/users/%E0%80%AF", null)).status());
    assertEquals(400, router.dispatch(request("GET", "/users//bob", null)).status());
    assertEquals(400, router.dispatch(request("GET", "/users/../admin", null)).status());
  }

  @Test
  void rejectsDuplicateCanonicalRouteSignatures() {
    final Router router = new Router();
    router.register("GET", "/users", request -> Response.ok("a"));

    assertThrows(IllegalStateException.class, () -> router.register("GET", "/users/", request -> Response.ok("b")));
    assertThrows(IllegalStateException.class, () -> router.register("get", "/users", request -> Response.ok("c")));

    router.register("GET", "/users/{id}", request -> Response.ok("id"));
    assertThrows(IllegalStateException.class, () -> router.register("GET", "/users/{userId}", request -> Response.ok("other")));
  }

  @Test
  void handlerExceptionPropagates() {
    final Router router = new Router();
    router.register("GET", "/boom", request -> {
      throw new IllegalStateException("nope");
    });

    final IllegalStateException error = assertThrows(
      IllegalStateException.class,
      () -> router.dispatch(request("GET", "/boom", null))
    );
    assertEquals("nope", error.getMessage());
  }

  @Test
  void loadReadsServiceRegistrarsPreservesProgrammaticMiddlewareAndSwapsAtomically() throws Exception {
    final BeanPool pool = BeanPool.create();
    final Router router = new Router();
    final MiddlewareHandler auth = (request, next) -> Response.status(401).body("denied");
    router.use(auth, -100);
    pool.put("router", router);
    pool.put("authMiddleware", auth);

    final Router loaded = Router.load(pool);
    assertSame(router, loaded);
    assertTrue(router.getRoutes().stream().anyMatch(route -> "GET".equals(route.method()) && "/loaded".equals(route.path())));
    assertEquals(1, router.middlewares().size());
    assertEquals(401, router.dispatch(request("GET", "/loaded", null)).status());

    final int readerCount = 8;
    final AtomicBoolean running = new AtomicBoolean(true);
    final AtomicInteger failures = new AtomicInteger(0);
    final CountDownLatch started = new CountDownLatch(readerCount);

    try (ExecutorService readers = Executors.newFixedThreadPool(readerCount)) {
      final List<Future<?>> futures = new ArrayList<>();
      for (int i = 0; i < readerCount; i++) {
        futures.add(readers.submit(() -> {
          started.countDown();
          while (running.get()) {
            try {
              final Response<?> response = router.dispatch(request("GET", "/loaded", null));
              if (response == null || response.status() != 401) {
                failures.incrementAndGet();
              }
            } catch (final Throwable error) {
              failures.incrementAndGet();
            }
          }
        }));
      }

      started.await();
      for (int i = 0; i < 200; i++) {
        Router.load(pool);
      }
      running.set(false);
      for (final Future<?> future : futures) {
        future.get();
      }
    }

    assertEquals(0, failures.get(), "atomic reload must never drop middleware or throw ConcurrentModificationException");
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
      this.closed = true;
      super.close();
    }
  }
}
