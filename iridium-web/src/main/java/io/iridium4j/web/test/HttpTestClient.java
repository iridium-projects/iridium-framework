package io.iridium4j.web.test;

import io.iridium4j.core.util.StringUtils;
import io.iridium4j.web.config.WebServerConfig;
import io.iridium4j.web.response.ResponseWriter;
import io.iridium4j.web.router.Router;
import io.iridium4j.web.view.Views;
import lombok.NonNull;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.function.Supplier;

/**
 * Fluent HTTP test client that works identically against a live server
 * ({@link #live(WebServerConfig)}, {@link #live(String)}) and an in-process
 * {@link Router} ({@link #mock(Router)}).
 */
public final class HttpTestClient {

  private final Supplier<String> baseUrlSupplier;
  private final HttpClient httpClient;
  private final Router router;
  private final ResponseWriter responseWriter;

  private HttpTestClient(
      final Supplier<String> baseUrlSupplier,
      final HttpClient httpClient,
      final Router router,
      final ResponseWriter responseWriter
  ) {
    this.baseUrlSupplier = baseUrlSupplier;
    this.httpClient = httpClient;
    this.router = router;
    this.responseWriter = responseWriter;
  }

  /**
   * Creates a live client backed by JDK {@link HttpClient} whose target base
   * URL is resolved dynamically from {@link WebServerConfig#baseUrl()} on each
   * request (so ephemeral port {@code 0} updates automatically once the server
   * binds).
   *
   * @param config the bound web server configuration
   * @return a live HTTP test client
   */
  public static HttpTestClient live(final @NonNull WebServerConfig config) {
    return new HttpTestClient(
        () -> StringUtils.stripTrailingSlash(config.baseUrl()),
        createHttpClient(),
        null,
        null
    );
  }

  /**
   * Creates a live client backed by JDK {@link HttpClient} targeting
   * {@code baseUrl}.
   *
   * @param baseUrl base URL such as {@code http://127.0.0.1:45678}
   * @return a live HTTP test client
   */
  public static HttpTestClient live(final @NonNull String baseUrl) {
    final String normalized = StringUtils.stripTrailingSlash(baseUrl);
    return new HttpTestClient(() -> normalized, createHttpClient(), null, null);
  }

  /**
   * Creates an in-process client dispatching directly through {@code router}
   * and serializing bodies via {@link ResponseWriter}.
   *
   * @param router the populated router
   * @return a mock HTTP test client
   */
  public static HttpTestClient mock(final Router router) {
    return mock(router, null);
  }

  /**
   * Creates an in-process client dispatching directly through {@code router}
   * using {@code views} for HTML view rendering when non-null.
   *
   * @param router the populated router
   * @param views  optional view registry
   * @return a mock HTTP test client
   */
  public static HttpTestClient mock(final @NonNull Router router, final Views views) {
    final ResponseWriter writer = views != null ? new ResponseWriter(views) : new ResponseWriter();
    return new HttpTestClient(() -> "", null, router, writer);
  }

  /**
   * Returns the resolved base URL, or an empty string in mock mode.
   *
   * @return the base URL
   */
  public String baseUrl() {
    return this.baseUrlSupplier.get();
  }

  /**
   * Starts a {@code GET} request.
   *
   * @param path request path
   * @return a mutable request builder
   */
  public HttpTestRequest get(final String path) {
    return this.request("GET", path);
  }

  /**
   * Starts a {@code POST} request.
   *
   * @param path request path
   * @return a mutable request builder
   */
  public HttpTestRequest post(final String path) {
    return this.request("POST", path);
  }

  /**
   * Starts a {@code PUT} request.
   *
   * @param path request path
   * @return a mutable request builder
   */
  public HttpTestRequest put(final String path) {
    return this.request("PUT", path);
  }

  /**
   * Starts a {@code PATCH} request.
   *
   * @param path request path
   * @return a mutable request builder
   */
  public HttpTestRequest patch(final String path) {
    return this.request("PATCH", path);
  }

  /**
   * Starts a {@code DELETE} request.
   *
   * @param path request path
   * @return a mutable request builder
   */
  public HttpTestRequest delete(final String path) {
    return this.request("DELETE", path);
  }

  /**
   * Starts a {@code HEAD} request.
   *
   * @param path request path
   * @return a mutable request builder
   */
  public HttpTestRequest head(final String path) {
    return this.request("HEAD", path);
  }

  /**
   * Starts an {@code OPTIONS} request.
   *
   * @param path request path
   * @return a mutable request builder
   */
  public HttpTestRequest options(final String path) {
    return this.request("OPTIONS", path);
  }

  /**
   * Starts a request with an explicit HTTP method.
   *
   * @param method HTTP method name
   * @param path   request path
   * @return a mutable request builder
   */
  public HttpTestRequest request(final @NonNull String method, final @NonNull String path) {
    return new HttpTestRequest(
        this.baseUrlSupplier,
        this.httpClient,
        this.router,
        this.responseWriter,
        method,
        path
    );
  }

  private static HttpClient createHttpClient() {
    return HttpClient.newBuilder()
        .version(HttpClient.Version.HTTP_1_1)
        .connectTimeout(Duration.ofSeconds(10))
        .followRedirects(HttpClient.Redirect.NEVER)
        .build();
  }
}
