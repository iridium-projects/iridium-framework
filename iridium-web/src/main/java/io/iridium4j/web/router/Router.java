package io.iridium4j.web.router;

import io.iridium4j.core.annotation.Internal;
import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.util.PathUtils;
import io.iridium4j.core.component.Component;
import io.iridium4j.web.middleware.MiddlewareHandler;
import io.iridium4j.web.middleware.MiddlewareEntry;
import io.iridium4j.web.webserver.WebRegistrar;
import lombok.Getter;
import io.iridium4j.web.middleware.MiddlewareChain;
import io.iridium4j.web.response.Response;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;

/**
 * Central route registry and request dispatcher. Routes are registered by
 * generated registrars and matched by method and path.
 */
@Getter
@Internal
@Component
public final class Router {

  /**
   * Shared empty path-variable map used when a route captured no variables.
   */
  public static final Map<String, String> NO_VARIABLES = Map.of();

  private final List<Route> routes = new ArrayList<>();
  private final Map<String, List<Route>> byMethod = new HashMap<>();
  private final Map<String, Route> exact = new HashMap<>();
  private final Map<String, Map<String, Route>> exactByMethod = new HashMap<>();
  private final Map<String, List<Route>> variableByMethod = new HashMap<>();
  private final List<MiddlewareEntry> middlewareHandlers = new ArrayList<>();

  private List<MiddlewareHandler> chain;
  private boolean hasVariableBodyRoutes;
  private boolean hasVariableBlockingRoutes;
  private boolean hasBlockingMiddleware;

  /**
   * Registers a route.
   *
   * @param method  the HTTP method
   * @param path    the path pattern
   * @param handler the handler invoked on a match
   */
  public void register(final String method, final String path, final Handler handler) {
    final Route route = new Route(method, PathUtils.normalize(path), handler);

    routes.add(route);

    byMethod.computeIfAbsent(route.method(), ignored -> new ArrayList<>()).add(route);

    if (route.exact()) {
      exact.put(route.method() + " " + route.path(), route);
      exactByMethod
        .computeIfAbsent(route.method(), ignored -> new HashMap<>())
        .put(route.path(), route);
    } else {
      variableByMethod.computeIfAbsent(route.method(), ignored -> new ArrayList<>()).add(route);
      hasVariableBodyRoutes |= route.readsBody();
      hasVariableBlockingRoutes |= route.blocking();
    }
  }

  private static String stripQuery(final String path) {
    return PathUtils.stripQuery(path);
  }

  /**
   * Adds a middleware to the chain applied to every dispatched request.
   *
   * @param middlewareHandler the middleware to add
   * @param priority          ordering priority; lower values run first
   */
  public void use(final MiddlewareHandler middlewareHandler, final int priority) {
    this.use(middlewareHandler, middlewareHandler.blocking(), priority);
  }

  /**
   * Adds a middleware to the chain and records whether it is blocking.
   *
   * @param middlewareHandler the middleware to add
   * @param blocking          whether the middleware may block
   * @param priority          ordering priority; lower values run first
   */
  public void use(final MiddlewareHandler middlewareHandler, final boolean blocking, final int priority) {
    final var entry = new MiddlewareEntry(
      middlewareHandler,
      priority
    );

    middlewareHandlers.add(entry);
    hasBlockingMiddleware |= blocking || middlewareHandler.blocking();
    chain = null;
  }

  /**
   * Reports whether the exact route for the given method and path consumes the
   * request body.
   *
   * @param method the HTTP method
   * @param path   the request path
   * @return {@code true} if the matched handler reads the body
   */
  public boolean readsBody(final String method, final String path) {
    final String normalizedMethod = Request.normalizeMethod(method);
    final String normalizedPath = PathUtils.normalize(stripQuery(path));
    final Map<String, Route> exactRoutes = exactByMethod.get(normalizedMethod);

    if (exactRoutes != null) {
      final Route route = exactRoutes.get(normalizedPath);
      if (route != null) {
        return route.readsBody();
      }
    }

    if (!hasVariableBodyRoutes) {
      return false;
    }

    return this.matchingVariableRoute(normalizedMethod, normalizedPath, true) != null;
  }

  /**
   * Reports whether the request must be dispatched away from the web server's
   * IO thread because its route reads a body, is marked blocking, or a
   * blocking middleware is installed.
   *
   * @param method the HTTP method
   * @param path   the request path, optionally including a query string
   * @return {@code true} if the request requires offloading
   */
  public boolean requiresOffload(final String method, final String path) {
    if (hasBlockingMiddleware) {
      return true;
    }

    final String normalizedMethod = Request.normalizeMethod(method);
    final String normalizedPath = PathUtils.normalize(stripQuery(path));
    final Map<String, Route> exactRoutes = exactByMethod.get(normalizedMethod);
    if (exactRoutes != null) {
      final Route route = exactRoutes.get(normalizedPath);
      if (route != null) {
        return route.readsBody() || route.blocking();
      }
    }
    if (!hasVariableBodyRoutes && !hasVariableBlockingRoutes) {
      return false;
    }
    return matchingVariableRoute(normalizedMethod, normalizedPath, false) != null;
  }

  private Route matchingVariableRoute(
    final String method,
    final String path,
    final boolean bodyOnly) {
    final List<Route> routes = variableByMethod.get(method);
    if (routes == null || routes.isEmpty()) {
      return null;
    }
    final String[] segments = Request.split(path);
    for (final Route route : routes) {
      if ((bodyOnly && !route.readsBody())
        || (!bodyOnly && !route.readsBody() && !route.blocking())) {
        continue;
      }
      if (route.matches(segments)) {
        return route;
      }
    }
    return null;
  }

  /**
   * Matches a request against the registered routes and invokes the handler.
   *
   * @param request the request to dispatch
   * @return the handler response, or a {@code 404} when no route matches
   * @throws Exception if handling fails
   */
  public Response<?> dispatch(final Request request) throws Exception {
    final String method = Request.normalizeMethod(request.method());
    final String rawPath = stripQuery(request.path());
    final String path = PathUtils.normalize(rawPath);
    final Map<String, Route> exactRoutes = exactByMethod.get(method);
    final Route exactRoute = exactRoutes == null ? null : exactRoutes.get(path);

    if (exactRoute != null) {
      return invoke(request, exactRoute);
    }

    final List<Route> routes = variableByMethod.get(method);

    if (routes == null || routes.isEmpty()) {
      return Response.notFound().build();
    }

    final String[] segments = request.segments() != null ? request.segments() : Request.split(path);

    for (final Route route : routes) {
      final Map<String, String> variables = route.match(segments);

      if (variables == null) {
        continue;
      }

      final Request matched = variables == NO_VARIABLES ? request : request.withPathVariables(variables);

      return this.invoke(matched, route);
    }

    return Response.notFound().build();
  }

  private static byte[] readBody(final Request request) throws Exception {
    final InputStream input = request.input();

    if (input == null) {
      return new byte[0];
    }

    final var bytes = input.readAllBytes();
    input.close();

    return bytes;

  }

  private Response<?> invoke(final Request request, final Route route) throws Exception {
    Request matched = request;

    if (route.readsBody() && matched.body() == null) {
      matched = matched.withBody(readBody(matched));
    }

    return invoke(matched, route.handler());
  }

  private Response<?> invoke(final Request request, final Handler terminal) throws Exception {
    final List<MiddlewareHandler> chain = this.middlewareChain();

    if (chain.isEmpty()) {
      return terminal.handle(request);
    }

    return new MiddlewareChain(chain, terminal).invoke(request);
  }

  private List<MiddlewareHandler> middlewareChain() {
    if (chain == null) {
      this.chain = middlewareHandlers.stream()
        .sorted()
        .map(MiddlewareEntry::handler)
        .toList();
    }

    return chain;
  }

  /**
   * Removes all registered routes and middleware from this router.
   */
  public void clear() {
    routes.clear();
    byMethod.clear();
    exact.clear();
    exactByMethod.clear();
    variableByMethod.clear();
    middlewareHandlers.clear();
    chain = null;
    hasVariableBodyRoutes = false;
    hasVariableBlockingRoutes = false;
    hasBlockingMiddleware = false;
  }

  /**
   * Creates or reloads a router populated by every {@link WebRegistrar} found on
   * the classpath against the process-wide {@link BeanPool#instance()}.
   *
   * @return the populated router
   */
  public static Router load() {
    return load(BeanPool.instance());
  }

  /**
   * Creates or reloads a router populated by every {@link WebRegistrar} found on
   * the classpath against {@code pool}. When a {@link Router} bean exists in
   * {@code pool}, it is cleared and repopulated in place so beans injecting the
   * router observe the active routes.
   *
   * @param pool the bean pool supplying controllers and middleware dependencies
   * @return the populated router
   */
  public static Router load(final BeanPool pool) {
    final BeanPool effectivePool = pool != null ? pool : BeanPool.instance();
    final Router router = effectivePool.find(Router.class).orElseGet(Router::new);
    router.clear();

    for (final WebRegistrar registrar : ServiceLoader.load(WebRegistrar.class)) {
      registrar.register(router, effectivePool);
    }

    return router;
  }
}
