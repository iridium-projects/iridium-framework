package io.iridium4j.ws.test;

import io.iridium4j.core.result.Result;
import io.iridium4j.ws.MessageNames;
import io.iridium4j.ws.WebSocketCodec;
import io.iridium4j.ws.WebSocketCodecs;
import io.iridium4j.ws.WebSocketFrame;

import java.net.http.WebSocket;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Connected WebSocket session for integration tests with buffered frame queues,
 * fragmented text assembly, typed Iridium frame encoding/decoding, and close
 * assertions.
 */
public final class WebSocketTestSession implements AutoCloseable {

  /**
   * Represents a WebSocket close frame.
   *
   * @param status close status code
   * @param reason close reason text
   */
  public record CloseFrame(int status, String reason) {
  }

  private final WebSocket socket;
  private final String subprotocol;
  private final BlockingQueue<String> messages;
  private final CompletableFuture<CloseFrame> closed;
  private volatile WebSocketCodec codec;

  /**
   * Creates a test session backed by a connected {@link WebSocket} and its
   * buffered receive queue and close future.
   *
   * @param socket      the connected WebSocket client
   * @param subprotocol the negotiated subprotocol, or {@code null}
   * @param messages    queue receiving assembled inbound text frames
   * @param closed      future completed when the remote peer closes or errors
   */
  WebSocketTestSession(
      final WebSocket socket,
      final String subprotocol,
      final BlockingQueue<String> messages,
      final CompletableFuture<CloseFrame> closed
  ) {
    this.socket = socket;
    this.subprotocol = subprotocol;
    this.messages = messages;
    this.closed = closed;
  }

  /**
   * Returns the negotiated subprotocol, or {@code null} when none was selected.
   *
   * @return the negotiated subprotocol
   */
  public String subprotocol() {
    return this.subprotocol;
  }

  /**
   * Sends a raw text frame.
   *
   * @param text text payload
   */
  public void sendText(final String text) {
    Objects.requireNonNull(text, "text must not be null");
    this.socket.sendText(text, true).join();
  }

  /**
   * Encodes and sends a typed message using {@link WebSocketFrame},
   * {@link MessageNames}, and the negotiated {@link WebSocketCodec}.
   *
   * @param message message object to encode and send
   */
  public void send(final Object message) {
    Objects.requireNonNull(message, "message must not be null");
    final Result<String, Exception> encoded = this.resolveCodec().encode(message);
    if (encoded.isErr()) {
      throw new IllegalStateException("Failed to encode WebSocket message " + message.getClass().getName(), encoded.unwrapErr());
    }
    final WebSocketFrame frame = new WebSocketFrame(MessageNames.of(message.getClass()), encoded.unwrap());
    this.sendText(frame.encode());
  }

  /**
   * Waits for the next text frame within {@code timeout}.
   *
   * @param timeout maximum duration to wait
   * @return the received text frame
   */
  public String awaitText(final Duration timeout) {
    Objects.requireNonNull(timeout, "timeout must not be null");
    try {
      final String received = this.messages.poll(timeout.toNanos(), TimeUnit.NANOSECONDS);
      if (received == null) {
        throw new AssertionError("Timed out after " + timeout + " waiting for WebSocket text frame");
      }
      return received;
    } catch (final InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new AssertionError("Interrupted while waiting for WebSocket text frame", interrupted);
    }
  }

  /**
   * Waits for the next frame and decodes it as {@code type} using
   * {@link WebSocketFrame} and the negotiated {@link WebSocketCodec}.
   *
   * @param type    expected message type
   * @param timeout maximum duration to wait
   * @param <T>     expected message type
   * @return the decoded message
   */
  public <T> T awaitMessage(final Class<T> type, final Duration timeout) {
    Objects.requireNonNull(type, "type must not be null");
    final String raw = this.awaitText(timeout);
    final WebSocketFrame frame = WebSocketFrame.decode(raw);
    final Result<T, Exception> decoded = this.resolveCodec().decode(frame.payload(), type);
    if (decoded.isErr()) {
      throw new AssertionError(
          "Failed to decode WebSocket frame of type '" + frame.type() + "' as " + type.getName(),
          decoded.unwrapErr()
      );
    }
    return decoded.unwrap();
  }

  /**
   * Waits for the remote peer to close the connection.
   *
   * @param timeout maximum duration to wait
   * @return the received close frame
   */
  public CloseFrame awaitClose(final Duration timeout) {
    Objects.requireNonNull(timeout, "timeout must not be null");
    try {
      return this.closed.get(timeout.toNanos(), TimeUnit.NANOSECONDS);
    } catch (final Exception failure) {
      if (failure instanceof InterruptedException) {
        Thread.currentThread().interrupt();
      }
      throw new AssertionError("Timed out after " + timeout + " waiting for WebSocket close", failure);
    }
  }

  /**
   * Waits for closure and asserts the received close status code.
   *
   * @param expectedStatus expected close status code (e.g. {@code 1000}, {@code 1008})
   * @param timeout        maximum duration to wait
   * @return the received close frame
   */
  public CloseFrame expectClosed(final int expectedStatus, final Duration timeout) {
    final CloseFrame frame = this.awaitClose(timeout);
    if (frame.status() != expectedStatus) {
      throw new AssertionError(
          String.format("Expected WebSocket close status %d but got %d (reason: %s)",
              expectedStatus, frame.status(), frame.reason())
      );
    }
    return frame;
  }

  /**
   * Closes the WebSocket session with explicit status and reason.
   *
   * @param status close status code
   * @param reason close reason
   */
  public void close(final int status, final String reason) {
    Objects.requireNonNull(reason, "reason must not be null");
    if (!this.socket.isOutputClosed()) {
      this.socket.sendClose(status, reason).join();
    }
  }

  @Override
  public void close() {
    if (!this.socket.isOutputClosed()) {
      this.socket.sendClose(WebSocket.NORMAL_CLOSURE, "").join();
    }
  }

  private WebSocketCodec resolveCodec() {
    WebSocketCodec resolved = this.codec;
    if (resolved == null) {
      resolved = WebSocketCodecs.select(this.subprotocol);
      this.codec = resolved;
    }
    return resolved;
  }

  /**
   * {@link WebSocket.Listener} that reassembles fragmented text frames into a
   * blocking queue and captures the remote close frame or transport error.
   */
  static final class BufferingListener implements WebSocket.Listener {

    final BlockingQueue<String> messages = new LinkedBlockingQueue<>();
    final CompletableFuture<CloseFrame> closed = new CompletableFuture<>();
    private final StringBuilder buffer = new StringBuilder();

    @Override
    public void onOpen(final WebSocket webSocket) {
      webSocket.request(1);
    }

    @Override
    public CompletionStage<?> onText(
        final WebSocket webSocket,
        final CharSequence data,
        final boolean last
    ) {
      this.buffer.append(data);
      if (last) {
        this.messages.offer(this.buffer.toString());
        this.buffer.setLength(0);
      }
      webSocket.request(1);
      return null;
    }

    @Override
    public CompletionStage<?> onClose(
        final WebSocket webSocket,
        final int statusCode,
        final String reason
    ) {
      this.closed.complete(new CloseFrame(statusCode, reason));
      return null;
    }

    @Override
    public void onError(final WebSocket webSocket, final Throwable error) {
      this.closed.completeExceptionally(error);
    }
  }
}
