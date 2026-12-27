package io.iridium4j.ws;

import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.result.Result;
import io.iridium4j.serialization.ObjectMapper;
import io.iridium4j.serialization.Serializable;
import io.iridium4j.serialization.SerializationTarget;
import io.iridium4j.serialization.SerializationType;
import io.iridium4j.session.WebSocketHandshake;
import io.iridium4j.session.WebSocketSession;
import io.iridium4j.validation.ConstraintViolation;
import io.iridium4j.ws.codec.MapperWebSocketCodec;
import io.iridium4j.ws.handler.WebSocketHandshakeDecision;
import io.iridium4j.ws.handler.WebSocketHandshakeInterceptor;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class WebSocketRouterTest {

  @Test
  void dispatchesLifecycleAndMessages() {
    final WebSocketRouter router = new WebSocketRouter();
    final RecordingConnection connection = new RecordingConnection("1", "/chat", null);
    final WebSocketSession session = new WebSocketSession(connection).codec(new TestCodec());
    final AtomicBoolean opened = new AtomicBoolean();
    final AtomicReference<Hello> received = new AtomicReference<>();
    final List<String> closed = new ArrayList<>();
    final AtomicReference<Throwable> failure = new AtomicReference<>();

    router.endpoint("/chat")
      .onOpen(ignored -> opened.set(true))
      .onMessage(Hello.class, (ignored, message) -> {
        received.set((Hello) message);
        return new Reply(message.toString());
      })
      .onClose((ignored, status, reason) -> closed.add(status + ":" + reason))
      .onError((ignored, error) -> failure.set(error));

    router.onOpen(session);
    assertTrue(opened.get());
    assertEquals(1, router.sessions().size());

    router.onMessage(session, new WebSocketFrame(MessageNames.of(Hello.class), "hello").encode());
    assertEquals(new Hello("hello"), received.get());
    assertEquals(1, connection.sent.size());
    assertTrue(connection.sent.getFirst().startsWith(MessageNames.of(Reply.class) + "\n"));

    router.onClose(session, 1000, "bye");
    assertEquals(List.of("1000:bye"), closed);
    assertFalse(router.sessions().iterator().hasNext());
    assertNull(failure.get());
  }

  @Test
  void rejectsUnknownEndpointsMessagesAndValidationFailuresWithSanitizedMessages() {
    final WebSocketRouter router = new WebSocketRouter();
    final RecordingConnection connection = new RecordingConnection("1", "/chat", null);
    final WebSocketSession session = new WebSocketSession(connection).codec(new TestCodec());
    final AtomicBoolean handled = new AtomicBoolean();

    router.endpoint("/chat")
      .onMessage(Hello.class, (ignored, message) -> {
        handled.set(true);
        return null;
      });

    router.onOpen(session);
    router.onMessage(session, new WebSocketFrame("secret-unknown-type", "payload").encode());

    assertEquals(1, connection.sent.size());
    assertTrue(connection.sent.getFirst().contains("unknown_type"));
    assertFalse(connection.sent.getFirst().contains("secret-unknown-type"));
    assertFalse(handled.get());

    router.onMessage(session, new WebSocketFrame(MessageNames.of(Hello.class), "null").encode());
    assertEquals(2, connection.sent.size());
    assertTrue(connection.sent.get(1).contains("validation_failed"));
    assertFalse(connection.sent.get(1).contains("invalidValue"));
    assertFalse(handled.get());

    final RecordingConnection stray = new RecordingConnection("2", "/secret-internal-path", null);
    final WebSocketSession unknown = new WebSocketSession(stray).codec(new TestCodec());
    router.onOpen(unknown);
    assertEquals(WebSocketSession.POLICY_VIOLATION, stray.closedWith);
    assertEquals("Unknown WebSocket endpoint", stray.closeReason);
    assertTrue(unknown.isClosed());

    final RecordingConnection badProtoConn = new RecordingConnection("3", "/chat", "evil.proto");
    final WebSocketSession badProto = new WebSocketSession(badProtoConn);
    router.onOpen(badProto);
    assertEquals(WebSocketSession.POLICY_VIOLATION, badProtoConn.closedWith);
    assertEquals("Unsupported subprotocol", badProtoConn.closeReason);
  }

  @Test
  void closesMalformedFramesAndReportsHandlerFailuresWithSanitized1011Fallback() {
    final WebSocketRouter router = new WebSocketRouter();
    final RecordingConnection malformedConn = new RecordingConnection("1", "/chat", null);
    final WebSocketSession malformedSession = new WebSocketSession(malformedConn).codec(new TestCodec());
    final AtomicReference<Throwable> error = new AtomicReference<>();
    final RuntimeException boom = new RuntimeException("sensitive db error");

    router.endpoint("/chat")
      .onMessage(Hello.class, (ignored, message) -> {
        throw boom;
      })
      .onError((ignored, failure) -> error.set(failure));

    router.onOpen(malformedSession);
    router.onMessage(malformedSession, "malformed");
    assertEquals(WebSocketSession.POLICY_VIOLATION, malformedConn.closedWith);
    assertEquals("Malformed WebSocket frame", malformedConn.closeReason);
    assertTrue(malformedSession.isClosed());

    // Subsequent frames on a closed session must be ignored
    router.onMessage(malformedSession, new WebSocketFrame(MessageNames.of(Hello.class), "hello").encode());
    assertNull(error.get());

    final RecordingConnection activeConn = new RecordingConnection("2", "/chat", null);
    final WebSocketSession activeSession = new WebSocketSession(activeConn).codec(new TestCodec());
    router.onOpen(activeSession);
    router.onMessage(activeSession, new WebSocketFrame(MessageNames.of(Hello.class), "hello").encode());
    assertEquals(boom, error.get());

    // Without @OnError, router logs server-side and closes with 1011 + sanitized message
    final WebSocketRouter noErrorHandlerRouter = new WebSocketRouter();
    noErrorHandlerRouter.endpoint("/fail").onMessage(Hello.class, (s, m) -> {
      throw new IllegalStateException("internal-secret-details");
    });
    final RecordingConnection failConn = new RecordingConnection("3", "/fail", null);
    final WebSocketSession failSession = new WebSocketSession(failConn).codec(new TestCodec());
    noErrorHandlerRouter.onOpen(failSession);
    noErrorHandlerRouter.onMessage(failSession, new WebSocketFrame(MessageNames.of(Hello.class), "hi").encode());
    assertEquals(WebSocketSession.INTERNAL_ERROR, failConn.closedWith);
    assertEquals("Internal server error", failConn.closeReason);
    assertFalse(failConn.closeReason.contains("internal-secret-details"));
  }

  @Test
  void closesAndRemovesSessionWhenOnOpenThrowsEvenWithNonClosingOnError() {
    final WebSocketRouter router = new WebSocketRouter();
    final AtomicReference<Throwable> caught = new AtomicReference<>();
    final RecordingConnection connection = new RecordingConnection("1", "/secure", null);
    final WebSocketSession session = new WebSocketSession(connection).codec(new TestCodec());

    router.endpoint("/secure")
      .onOpen(ignored -> {
        throw new SecurityException("missing token");
      })
      .onError((ignored, error) -> caught.set(error));

    router.onOpen(session);

    assertInstanceOf(SecurityException.class, caught.get());
    assertTrue(session.isClosed());
    assertEquals(WebSocketSession.INTERNAL_ERROR, connection.closedWith);
    assertEquals("Internal server error", connection.closeReason);
    assertTrue(router.sessions().isEmpty());
  }

  @Test
  void gatesBroadcastsUntilOnOpenSucceedsAndPreventsLeaksWhenClosedDuringOnOpen() throws Exception {
    final WebSocketRouter router = new WebSocketRouter();
    final CountDownLatch enteredOpen = new CountDownLatch(1);
    final CountDownLatch releaseOpen = new CountDownLatch(1);

    router.endpoint("/chat").onOpen(ignored -> {
      enteredOpen.countDown();
      if (!releaseOpen.await(5, TimeUnit.SECONDS)) {
        throw new IllegalStateException("timed out waiting for release");
      }
    });

    final RecordingConnection connection = new RecordingConnection("1", "/chat", null);
    final WebSocketSession session = new WebSocketSession(connection).codec(new TestCodec());

    try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
      final Future<?> opening = executor.submit(() -> router.onOpen(session));
      assertTrue(enteredOpen.await(5, TimeUnit.SECONDS));

      assertTrue(router.sessions().isEmpty(), "OPENING session must not appear in sessions()");
      router.broadcast("/chat", new Reply("secret-during-open"));
      assertTrue(connection.sent.isEmpty(), "OPENING session must not receive broadcasts");

      releaseOpen.countDown();
      opening.get(5, TimeUnit.SECONDS);
    }

    assertEquals(1, router.sessions().size());
    router.broadcast("/chat", new Reply("after-open"));
    assertEquals(1, connection.sent.size());

    // @OnOpen closing session and returning normally must not leak session
    final WebSocketRouter selfCloseRouter = new WebSocketRouter();
    selfCloseRouter.endpoint("/self").onOpen(s -> s.close(WebSocketSession.POLICY_VIOLATION, "rejected"));
    final RecordingConnection selfCloseConn = new RecordingConnection("2", "/self", null);
    final WebSocketSession selfCloseSession = new WebSocketSession(selfCloseConn).codec(new TestCodec());
    selfCloseRouter.onOpen(selfCloseSession);
    assertTrue(selfCloseRouter.sessions().isEmpty());

    // Concurrent onClose during @OnOpen must not leak session or invoke @OnClose
    final WebSocketRouter raceRouter = new WebSocketRouter();
    final CountDownLatch raceEntered = new CountDownLatch(1);
    final CountDownLatch raceRelease = new CountDownLatch(1);
    final AtomicBoolean onCloseCalled = new AtomicBoolean(false);
    raceRouter.endpoint("/race")
      .onOpen(ignored -> {
        raceEntered.countDown();
        raceRelease.await(5, TimeUnit.SECONDS);
      })
      .onClose((s, code, reason) -> onCloseCalled.set(true));
    final RecordingConnection raceConn = new RecordingConnection("3", "/race", null);
    final WebSocketSession raceSession = new WebSocketSession(raceConn).codec(new TestCodec());
    try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
      final Future<?> opening = executor.submit(() -> raceRouter.onOpen(raceSession));
      assertTrue(raceEntered.await(5, TimeUnit.SECONDS));
      raceRouter.onClose(raceSession, WebSocketSession.NORMAL, "peer dropped");
      raceRelease.countDown();
      opening.get(5, TimeUnit.SECONDS);
    }
    assertTrue(raceRouter.sessions().isEmpty(), "session closed mid-@OnOpen must never leak to ACTIVE");
    assertFalse(onCloseCalled.get(), "@OnClose must not run for a session that never reached ACTIVE");
  }

  @Test
  void omitsInvalidValueFromWebSocketErrorAndEncodesMapsDirectly() {
    final List<ConstraintViolation> source = new ArrayList<>();
    source.add(new ConstraintViolation("password", "too short", "super-secret-password"));
    final WebSocketError error = new WebSocketError("validation_failed", "Message failed validation", source);
    source.clear();

    assertEquals(1, error.violations().size());
    final Map<String, Object> payload = error.payload();
    @SuppressWarnings("unchecked")
    final List<Map<String, Object>> violations = (List<Map<String, Object>>) payload.get("violations");
    assertEquals(1, violations.size());
    assertEquals("password", violations.getFirst().get("field"));
    assertEquals("too short", violations.getFirst().get("message"));
    assertFalse(violations.getFirst().containsKey("invalidValue"));

    final AtomicBoolean usedUntypedSerialize = new AtomicBoolean(false);
    final ObjectMapper spyMapper = new ObjectMapper() {
      @Override
      public Serializable.Format format() {
        return Serializable.Format.JSON;
      }

      @Override
      public Result<String, Exception> serialize(final Object value) {
        usedUntypedSerialize.set(true);
        return Result.ok("{\"ok\":true}");
      }

      @Override
      public <T> Result<String, Exception> serialize(final SerializationTarget<T> target) {
        return Result.err(new IllegalStateException("Map must be encoded via ObjectMapper.serialize(Object)"));
      }

      @Override
      public <T> Result<byte[], Exception> serializeBytes(final SerializationTarget<T> target) {
        return Result.ok(new byte[0]);
      }

      @Override
      public <T> Result<SerializationTarget<T>, Exception> deserialize(
        final String content,
        final SerializationType<T> type
      ) {
        return Result.err(new UnsupportedOperationException());
      }

      @Override
      public <T> Result<SerializationTarget<T>, Exception> deserializeBytes(
        final byte[] content,
        final SerializationType<T> type
      ) {
        return Result.err(new UnsupportedOperationException());
      }
    };

    final MapperWebSocketCodec codec = new MapperWebSocketCodec("test.json", Serializable.Format.JSON, () -> spyMapper) {
    };
    final Result<String, Exception> encoded = codec.encode(payload);
    assertTrue(encoded.isOk());
    assertTrue(usedUntypedSerialize.get());
  }

  @Test
  void evaluatesHandshakeMetadataAndInterceptors() {
    final InetSocketAddress remote = InetSocketAddress.createUnresolved("127.0.0.1", 54321);
    final WebSocketHandshake handshake = WebSocketHandshake.of(
      "/chat?token=abc%20123&tag=one&tag=two",
      Map.of(
        "Origin", List.of("https://app.example.com"),
        "Authorization", List.of("Bearer jwt-token"),
        "Cookie", List.of("SID=sess-42; theme=dark")
      ),
      remote
    );

    assertEquals("/chat", handshake.path());
    assertEquals("/chat?token=abc%20123&tag=one&tag=two", handshake.uri());
    assertEquals("https://app.example.com", handshake.origin());
    assertEquals("Bearer jwt-token", handshake.header("authorization"));
    assertEquals(List.of("Bearer jwt-token"), handshake.headers("AUTHORIZATION"));
    assertEquals("abc 123", handshake.query("token"));
    assertEquals(List.of("one", "two"), handshake.queries("tag"));
    assertEquals("sess-42", handshake.cookie("SID"));
    assertEquals("dark", handshake.cookie("theme"));
    assertEquals(remote, handshake.remoteAddress());

    final WebSocketHandshakeInterceptor diAuth = hs -> WebSocketHandshakeDecision.accept(Map.of("user", "alice"));
    final WebSocketRouter router = new WebSocketRouter(List.of(diAuth));
    router.beforeHandshake(hs -> WebSocketHandshakeDecision.accept(Map.of("role", "member")));
    router.endpoint("/chat").beforeHandshake(hs ->
      "sess-42".equals(hs.cookie("SID"))
        ? WebSocketHandshakeDecision.accept(Map.of("sid", "sess-42"))
        : WebSocketHandshakeDecision.unauthorized("Missing SID")
    );

    final WebSocketHandshakeDecision accepted = router.beforeHandshake(handshake);
    final WebSocketHandshakeDecision.Accept accept = assertInstanceOf(WebSocketHandshakeDecision.Accept.class, accepted);
    assertEquals(Map.of("user", "alice", "role", "member", "sid", "sess-42"), accept.attributes());

    final WebSocketHandshake noCookie = WebSocketHandshake.empty("/chat");
    final WebSocketHandshakeDecision rejected = router.beforeHandshake(noCookie);
    final WebSocketHandshakeDecision.Reject reject = assertInstanceOf(WebSocketHandshakeDecision.Reject.class, rejected);
    assertEquals(401, reject.statusCode());
    assertEquals("Missing SID", reject.message());

    assertThrows(IllegalArgumentException.class, () -> WebSocketHandshakeDecision.reject(200, "invalid"));
    assertEquals(403, WebSocketHandshakeDecision.forbidden("Denied").statusCode());

    final BeanPool pool = BeanPool.create();
    final WebSocketRouter pooledRouter = new WebSocketRouter();
    pooledRouter.beforeHandshake(hs -> WebSocketHandshakeDecision.accept(Map.of("prog", true)));
    pool.put("webSocketRouter", pooledRouter);
    pool.put("diInterceptor", (WebSocketHandshakeInterceptor) hs -> WebSocketHandshakeDecision.accept(Map.of("di", true)));
    WebSocketRouter.load(pool);

    final WebSocketHandshakeDecision loadedDecision = pooledRouter.beforeHandshake(WebSocketHandshake.empty("/chat"));
    final WebSocketHandshakeDecision.Accept loadedAccept = assertInstanceOf(
      WebSocketHandshakeDecision.Accept.class,
      loadedDecision
    );
    assertEquals(Map.of("di", true, "prog", true), loadedAccept.attributes());
  }

  @Test
  void broadcastsReturnedMessagesToTheTargetEndpoint() {
    final WebSocketRouter router = new WebSocketRouter();
    final RecordingConnection first = new RecordingConnection("1", "/chat", null);
    final RecordingConnection second = new RecordingConnection("2", "/chat", null);
    final RecordingConnection other = new RecordingConnection("3", "/other", null);

    final WebSocketSession one = new WebSocketSession(first).codec(new TestCodec());
    final WebSocketSession two = new WebSocketSession(second).codec(new TestCodec());
    final WebSocketSession elsewhere = new WebSocketSession(other).codec(new TestCodec());

    router.endpoint("/chat")
      .onMessage(Hello.class, "/chat", (session, message) -> new Reply("broadcast"));
    router.endpoint("/other").onOpen(ignored -> {
    });

    router.onOpen(one);
    router.onOpen(two);
    router.onOpen(elsewhere);

    router.onMessage(one, new WebSocketFrame(MessageNames.of(Hello.class), "hello").encode());

    assertEquals(1, first.sent.size());
    assertEquals(1, second.sent.size());
    assertTrue(other.sent.isEmpty());
  }

  @Test
  void parsesProtocolIds() {
    assertEquals("json", WebSocketCodecs.id(null));
    assertEquals("json", WebSocketCodecs.id(" "));
    assertEquals("xml", WebSocketCodecs.id("iridium.xml"));
    assertEquals("xml", WebSocketCodecs.id("xml, iridium.json"));
    assertEquals("custom", WebSocketCodecs.id("custom"));
  }
}
