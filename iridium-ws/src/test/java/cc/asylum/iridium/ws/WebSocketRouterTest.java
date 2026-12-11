package cc.asylum.iridium.ws;

import cc.asylum.iridium.session.WebSocketSession;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
    assertEquals(null, failure.get());
  }

  @Test
  void rejectsUnknownEndpointsMessagesAndValidationFailures() {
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
    router.onMessage(session, new WebSocketFrame("missing", "payload").encode());

    assertEquals(1, connection.sent.size());
    assertTrue(connection.sent.getFirst().contains("unknown_type"));
    assertFalse(handled.get());

    router.onMessage(session, new WebSocketFrame(MessageNames.of(Hello.class), "null").encode());
    assertEquals(2, connection.sent.size());
    assertTrue(connection.sent.get(1).contains("validation_failed"));
    assertFalse(handled.get());

    final RecordingConnection stray = new RecordingConnection("2", "/nowhere", null);
    final WebSocketSession unknown = new WebSocketSession(stray).codec(new TestCodec());
    router.onOpen(unknown);
    assertEquals(WebSocketSession.POLICY_VIOLATION, stray.closedWith);
  }

  @Test
  void closesMalformedFramesAndReportsHandlerFailures() {
    final WebSocketRouter router = new WebSocketRouter();
    final RecordingConnection connection = new RecordingConnection("1", "/chat", null);
    final WebSocketSession session = new WebSocketSession(connection).codec(new TestCodec());
    final AtomicReference<Throwable> error = new AtomicReference<>();
    final RuntimeException boom = new RuntimeException("boom");

    router.endpoint("/chat")
        .onMessage(Hello.class, (ignored, message) -> {
          throw boom;
        })
        .onError((ignored, failure) -> error.set(failure));

    router.onOpen(session);
    router.onMessage(session, "malformed");
    assertEquals(WebSocketSession.POLICY_VIOLATION, connection.closedWith);

    router.onMessage(session, new WebSocketFrame(MessageNames.of(Hello.class), "hello").encode());
    assertEquals(boom, error.get());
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
