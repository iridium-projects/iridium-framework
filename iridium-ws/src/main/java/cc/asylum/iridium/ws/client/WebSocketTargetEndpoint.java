package cc.asylum.iridium.ws.client;

import java.net.URI;

/**
 * Validated WebSocket target endpoint resolved from a URL or configuration.
 *
 * @param uri the full WebSocket URI
 * @param host the target host
 * @param port the target TCP port
 * @param path the normalized request path
 * @param secure whether the endpoint uses {@code wss://}
 */
public record WebSocketTargetEndpoint(
  URI uri,
  String host,
  int port,
  String path,
  boolean secure
) {
}
