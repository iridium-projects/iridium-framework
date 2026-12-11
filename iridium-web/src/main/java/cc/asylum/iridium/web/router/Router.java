package cc.asylum.iridium.web.router;

import cc.asylum.iridium.core.annotation.Internal;
import cc.asylum.iridium.core.bean.BeanPool;
import cc.asylum.iridium.core.util.Paths;
import cc.asylum.iridium.core.component.Component;
import cc.asylum.iridium.web.webserver.WebRegistrar;
import lombok.Getter;
import cc.asylum.iridium.web.middleware.Middleware;
import cc.asylum.iridium.web.middleware.MiddlewareChain;
import cc.asylum.iridium.web.response.Response;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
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
  private final List<Middleware> middlewares = new ArrayList<>();

  private List<Middleware> chain;

  /**
   * Registers a route.
   *
   * @param method the HTTP method
   * @param path the path pattern
   * @param handler the handler invoked on a match
   */
  public void register(final String method, final String path, final Handler handler) {
    final Route route = new Route(method, Paths.normalize(path), handler);

    routes.add(route);

    byMethod.computeIfAbsent(route.method(), ignored -> new ArrayList<>()).add(route);

    if (route.exact()) {
      exact.put(route.method() + " " + route.path(), route);
    }
  }

  private static String stripQuery(final String path) {
    if (path == null) {
      return "/";
    }

    final int query = path.indexOf('?');
    return query < 0 ? path : path.substring(0, query);
  }

  /**
   * Adds a middleware to the chain applied to every dispatched request.
   *
   * @param middleware the middleware to add
   */
  public void use(final Middleware middleware) {
    middlewares.add(middleware);
    chain = null;
  }

  /**
   * Reports whether the exact route for the given method and path consumes the
   * request body.
   *
   * @param method the HTTP method
   * @param path the request path
   * @return {@code true} if the matched handler reads the body
   */
  public boolean readsBody(final String method, final String path) {
    final Route route = exact.get(Request.normalizeMethod(method) + " " + Paths.normalize(stripQuery(path)));
    return route != null && route.readsBody();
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
    final String path = Paths.normalize(stripQuery(request.path()));
    final Route exactRoute = exact.get(method + " " + path);

    if (exactRoute != null) {
      return invoke(request, exactRoute);
    }

    final List<Route> routes = byMethod.get(method);

    if (routes == null) {
      return Response.notFound().build();
    }

    final String[] segments = request.segments() != null ? request.segments() : Request.split(path);

    for (final Route route : routes) {
      if (route.exact()) {
        continue;
      }

      final Map<String, String> variables = route.match(segments);

      if (variables == null) {
        continue;
      }

      final Request matched = variables == NO_VARIABLES ? request : request.withPathVariables(variables);

      return invoke(matched, route);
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
    final List<Middleware> chain = middlewareChain();

    if (chain.isEmpty()) {
      return terminal.handle(request);
    }

    return new MiddlewareChain(chain, terminal).invoke(request);
  }

  private List<Middleware> middlewareChain() {
    if (chain == null) {
      chain = middlewares.stream().sorted(Comparator.comparingInt(Middleware::priority)).toList();
    }

    return chain;
  }

  /**
   * Creates a router populated by every {@link WebRegistrar} found on the
   * classpath.
   *
   * @return the populated router
   */
  public static Router load() {
    final Router router = new Router();

    for (final WebRegistrar registrar : ServiceLoader.load(WebRegistrar.class)) {
      registrar.register(router);
    }

    return router;
  }
}
