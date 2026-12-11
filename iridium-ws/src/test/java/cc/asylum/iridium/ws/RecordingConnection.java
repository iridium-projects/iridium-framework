package cc.asylum.iridium.ws;

import cc.asylum.iridium.session.WebSocketConnection;

import java.util.ArrayList;
import java.util.List;

final class RecordingConnection implements WebSocketConnection {

  private final String id;
  private final String path;
  private final String protocol;
  final List<String> sent = new ArrayList<>();
  int closedWith = -1;
  String closeReason;

  RecordingConnection(final String id, final String path, final String protocol) {
    this.id = id;
    this.path = path;
    this.protocol = protocol;
  }

  @Override
  public String id() {
    return id;
  }

  @Override
  public String path() {
    return path;
  }

  @Override
  public String protocol() {
    return protocol;
  }

  @Override
  public void sendText(final String text) {
    sent.add(text);
  }

  @Override
  public void close(final int status, final String reason) {
    closedWith = status;
    closeReason = reason;
  }
}
