package io.iridium4j.web.test;

/**
 * Selects how the embedded HTTP server is configured for a test context.
 */
public enum WebEnvironment {

  /**
   * Starts the real {@link io.iridium4j.web.webserver.WebServer} bound to
   * {@code 127.0.0.1} on an OS-assigned ephemeral port ({@code 0}) and exposes
   * a live {@link HttpTestClient} wired to {@link io.iridium4j.web.config.WebServerConfig}.
   */
  RANDOM_PORT,

  /**
   * Populates the context's {@link io.iridium4j.web.router.Router} in-process
   * without binding any TCP socket and exposes an in-process
   * {@link HttpTestClient}.
   */
  MOCK,

  /**
   * Skips starting {@link io.iridium4j.web.webserver.WebServerLifecycle} and
   * registers no HTTP test client.
   */
  NONE
}
