package io.iridium4j.ws;

import io.iridium4j.session.WebSocketConnection;
import io.iridium4j.session.WebSocketHandshake;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

final class RecordingConnection implements WebSocketConnection {

  private final String id;
  private final String path;
  private final String protocol;
  private final WebSocketHandshake handshake;
  final List<String> sent = new CopyOnWriteArrayList<>();
  volatile int closedWith = -1;
  volatile String closeReason;

  RecordingConnection(final String id, final String path, final String protocol) {
    this(id, path, protocol, WebSocketHandshake.empty(path));
  }

  RecordingConnection(
    final String id,
    final String path,
    final String protocol,
    final WebSocketHandshake handshake
  ) {
    this.id = id;
    this.path = path;
    this.protocol = protocol;
    this.handshake = handshake;
  }

  @Override
  public String id() {
    return this.id;
  }

  @Override
  public String path() {
    return this.path;
  }

  @Override
  public String protocol() {
    return this.protocol;
  }

  @Override
  public WebSocketHandshake handshake() {
    return this.handshake;
  }

  @Override
  public void sendText(final String text) {
    this.sent.add(text);
  }

  @Override
  public void close(final int status, final String reason) {
    this.closedWith = status;
    this.closeReason = reason;
  }
}
