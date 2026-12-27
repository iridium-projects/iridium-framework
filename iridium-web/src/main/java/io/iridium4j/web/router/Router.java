package io.iridium4j.web.router;

import io.iridium4j.core.annotation.Internal;
import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.component.Component;
import io.iridium4j.core.component.Middleware;
import io.iridium4j.core.result.Result;
import io.iridium4j.core.util.PathUtils;
import io.iridium4j.web.controller.Blocking;
import io.iridium4j.web.middleware.MiddlewareChain;
import io.iridium4j.web.middleware.MiddlewareHandler;
import io.iridium4j.web.response.Response;
import io.iridium4j.web.webserver.WebRegistrar;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.ServiceLoader;
import java.util.Set;

/**
 * Central route registry and request dispatcher.
 *
 * <p>Routing tables and pre-sorted middleware chains are stored as immutable
 * snapshots published via a single {@code volatile} reference so hot-path
 * dispatch is lock-free and live reloads via {@link #load(BeanPool)} swap state
 * atomically without dropping middleware.
 */
@Internal
@Component
public final class Router {

  /**
   * Shared empty path-variable map used when a route captured no variables.
   */
  public static final Map<String, String> NO_VARIABLES = Map.of();

  private static final Handler NOT_FOUND = _ -> Response.notFound().build();

  private final Object mutationLock = new Object();
  private volatile RouteTable state = RouteTable.EMPTY;

  /**
   * Registers a programmatic route, rejecting duplicate canonical route
   * signatures.
   *
   * @param method  the HTTP method
   * @param path    the path pattern
   * @param handler the handler invoked on a match
   * @throws IllegalStateException if a route with the same canonical signature is already registered
   */
  public void register(final String method, final String path, final Handler handler) {
    Objects.requireNonNull(handler, "handler must not be null");
    final Route route = new Route(method, PathUtils.normalize(path), handler);

    synchronized (this.mutationLock) {
      final RouteTable.Builder builder = RouteTable.Builder.from(this.state);
      builder.addProgrammaticRoute(route);
      this.state = builder.build();
    }
  }

  /**
   * Adds a programmatic middleware to the chain applied to every valid
   * dispatched HTTP request (including unmatched {@code 404} requests, where
   * {@link Request#matchedRoute()} is empty).
   *
   * @param middlewareHandler the middleware to add
   * @param priority          ordering priority; lower values run first
   */
  public void use(final MiddlewareHandler middlewareHandler, final int priority) {
    Objects.requireNonNull(middlewareHandler, "middlewareHandler must not be null");
    this.use(middlewareHandler, middlewareHandler.blocking(), priority);
  }

  /**
   * Adds a programmatic middleware to the chain and records whether it is
   * blocking. Middleware wraps all valid HTTP requests including unmatched
   * {@code 404} responses (with {@link Request#matchedRoute()} empty on
   * {@code 404}).
   *
   * @param middlewareHandler the middleware to add
   * @param blocking          whether the middleware may block
   * @param priority          ordering priority; lower values run first
   */
  public void use(final MiddlewareHandler middlewareHandler, final boolean blocking, final int priority) {
    Objects.requireNonNull(middlewareHandler, "middlewareHandler must not be null");
    final RegisteredMiddleware entry = new RegisteredMiddleware(
      middlewareHandler,
      blocking || middlewareHandler.blocking(),
      priority
    );

    synchronized (this.mutationLock) {
      final RouteTable.Builder builder = RouteTable.Builder.from(this.state);
      builder.addProgrammaticMiddleware(entry);
      this.state = builder.build();
    }
  }

  /**
   * Adds a registrar-managed middleware bean to the chain. Intended for
   * generated {@link WebRegistrar} implementations.
   *
   * @param middlewareHandler the middleware bean resolved from {@link BeanPool}
   * @param blocking          whether the middleware may block
   * @param priority          ordering priority; lower values run first
   */
  public void useRegistered(final MiddlewareHandler middlewareHandler, final boolean blocking, final int priority) {
    Objects.requireNonNull(middlewareHandler, "middlewareHandler must not be null");
    final RegisteredMiddleware entry = new RegisteredMiddleware(
      middlewareHandler,
      blocking || middlewareHandler.blocking(),
      priority
    );

    synchronized (this.mutationLock) {
      final RouteTable.Builder builder = RouteTable.Builder.from(this.state);
      builder.addRegistrarMiddleware(entry);
      this.state = builder.build();
    }
  }

  /**
   * Returns an immutable snapshot of all active routes.
   *
   * @return the registered routes
   */
  public List<Route> getRoutes() {
    return this.state.routes;
  }

  /**
   * Returns an immutable snapshot of the ordered middleware chain.
   *
   * @return the ordered middleware handlers
   */
  public List<MiddlewareHandler> middlewares() {
    return this.state.chain;
  }

  /**
   * Reports whether the route matching the given HTTP method (case-sensitive)
   * and decoded path consumes the request body.
   *
   * @param method the HTTP method
   * @param path   the request path
   * @return {@code true} if the matched handler reads the body
   */
  public boolean readsBody(final String method, final String path) {
    if (method == null) {
      return false;
    }

    final Result<PathUtils.DecodedPath, String> decodedResult = PathUtils.decodePath(path);
    if (decodedResult.isErr()) {
      return false;
    }

    final RouteTable table = this.state;
    final PathUtils.DecodedPath decoded = decodedResult.unwrap();
    final Map<String, Route> exactRoutes = table.exactByMethod.get(method);
    if (exactRoutes != null) {
      final Route route = exactRoutes.get(decoded.path());
      if (route != null) {
        return route.readsBody();
      }
    }

    if (!table.hasVariableBodyRoutes) {
      return false;
    }

    return this.matchingVariableRoute(table, method, decoded.segments(), true) != null;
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
    final Result<PathUtils.DecodedPath, String> decodedResult = PathUtils.decodePath(path);
    if (decodedResult.isErr()) {
      return false;
    }

    final RouteTable table = this.state;
    if (table.hasBlockingMiddleware) {
      return true;
    }

    if (method == null) {
      return false;
    }

    final PathUtils.DecodedPath decoded = decodedResult.unwrap();
    final Map<String, Route> exactRoutes = table.exactByMethod.get(method);
    if (exactRoutes != null) {
      final Route route = exactRoutes.get(decoded.path());
      if (route != null) {
        return route.readsBody() || route.blocking();
      }
    }

    if (!table.hasVariableBodyRoutes && !table.hasVariableBlockingRoutes) {
      return false;
    }

    return this.matchingVariableRoute(table, method, decoded.segments(), false) != null;
  }

  private Route matchingVariableRoute(
    final RouteTable table,
    final String method,
    final String[] segments,
    final boolean bodyOnly
  ) {
    final List<Route> routes = table.variableByMethod.get(method);
    if (routes == null || routes.isEmpty()) {
      return null;
    }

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
   * Matches a request against the registered routes (using case-sensitive HTTP
   * method matching and segment percent-decoding) and invokes the middleware
   * chain and terminal handler.
   *
   * @param request the request to dispatch
   * @return the handler response, a {@code 400} for invalid paths, or a
   *         middleware-wrapped {@code 404} when no route matches
   * @throws Exception if handling fails
   */
  public Response<?> dispatch(final Request request) throws Exception {
    final RouteTable table = this.state;
    final Result<PathUtils.DecodedPath, String> decodedResult = PathUtils.decodePath(request.path());
    if (decodedResult.isErr()) {
      return Response.badRequest().body("Invalid request path");
    }

    final PathUtils.DecodedPath decoded = decodedResult.unwrap();
    final String normalizedPath = decoded.path();
    final String[] segments = decoded.segments();
    final String method = request.method();

    if (method != null) {
      final Map<String, Route> exactRoutes = table.exactByMethod.get(method);
      final Route exactRoute = exactRoutes == null ? null : exactRoutes.get(normalizedPath);
      if (exactRoute != null) {
        final Request normalized = request.withRouting(normalizedPath, segments, NO_VARIABLES, exactRoute);
        return this.invoke(table, normalized, exactRoute);
      }

      final List<Route> routes = table.variableByMethod.get(method);
      if (routes != null) {
        for (final Route route : routes) {
          final Map<String, String> variables = route.match(segments);
          if (variables == null) {
            continue;
          }

          final Request normalized = request.withRouting(normalizedPath, segments, variables, route);
          return this.invoke(table, normalized, route);
        }
      }
    }

    final Request unmatched = request.withRouting(normalizedPath, segments, NO_VARIABLES, null);
    return this.invoke(table, unmatched, NOT_FOUND);
  }

  private byte[] readBody(final Request request) throws Exception {
    final InputStream input = request.input();
    if (input == null) {
      return new byte[0];
    }

    try (input) {
      return input.readAllBytes();
    }
  }

  private Response<?> invoke(final RouteTable table, final Request request, final Route route) throws Exception {
    final Handler terminal = route.readsBody()
      ? req -> {
        final Request withBody = req.body() == null ? req.withBody(this.readBody(req)) : req;
        return route.handler().handle(withBody);
      }
      : route.handler();

    return this.invoke(table, request, terminal);
  }

  private Response<?> invoke(final RouteTable table, final Request request, final Handler terminal) throws Exception {
    final List<MiddlewareHandler> chain = table.chain;
    if (chain.isEmpty()) {
      return terminal.handle(request);
    }

    return new MiddlewareChain(chain, terminal).invoke(request);
  }

  /**
   * Removes all registered routes and middleware from this router.
   */
  public void clear() {
    synchronized (this.mutationLock) {
      this.state = RouteTable.EMPTY;
    }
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
   * the classpath against {@code pool}, building a fresh immutable routing
   * table off-line and swapping it into place atomically while preserving
   * programmatic registrations.
   *
   * @param pool the bean pool supplying controllers and middleware dependencies
   * @return the populated router
   */
  public static Router load(final BeanPool pool) {
    final BeanPool effectivePool = pool != null ? pool : BeanPool.instance();
    final Router router = effectivePool.find(Router.class).orElseGet(Router::new);
    router.reloadFrom(effectivePool);
    return router;
  }

  private void reloadFrom(final BeanPool pool) {
    final List<WebRegistrar> registrars = new ArrayList<>();
    for (final WebRegistrar registrar : ServiceLoader.load(WebRegistrar.class)) {
      registrars.add(registrar);
    }
    registrars.sort(Comparator.comparing(registrar -> registrar.getClass().getName()));

    final Router staging = new Router();
    for (final WebRegistrar registrar : registrars) {
      registrar.register(staging, pool);
    }

    final RouteTable staged = staging.state;
    final List<MiddlewareHandler> poolMiddlewares = pool.all(MiddlewareHandler.class);

    synchronized (this.mutationLock) {
      final RouteTable current = this.state;
      final RouteTable.Builder builder = new RouteTable.Builder();

      for (final Route route : current.programmaticRoutes) {
        builder.addProgrammaticRoute(route);
      }
      for (final RegisteredMiddleware middleware : current.programmaticMiddlewares) {
        builder.addProgrammaticMiddleware(middleware);
      }

      for (final Route route : staged.routes) {
        builder.addRegistrarRoute(route);
      }
      for (final RegisteredMiddleware middleware : staged.allMiddlewares) {
        builder.addRegistrarMiddleware(middleware);
      }

      for (final MiddlewareHandler bean : poolMiddlewares) {
        if (bean == null) {
          continue;
        }
        final Middleware annotation = bean.getClass().getAnnotation(Middleware.class);
        final int priority = annotation != null ? annotation.priority() : 0;
        final boolean blocking = bean.blocking() || bean.getClass().isAnnotationPresent(Blocking.class);
        builder.addRegistrarMiddleware(new RegisteredMiddleware(bean, blocking, priority));
      }

      this.state = builder.build();
    }
  }

  private record RegisteredMiddleware(MiddlewareHandler handler, boolean blocking, int priority) {
  }

  private static final class RouteTable {

    private static final RouteTable EMPTY = new RouteTable(
      List.of(),
      Map.of(),
      Map.of(),
      List.of(),
      List.of(),
      List.of(),
      List.of(),
      List.of(),
      List.of(),
      false,
      false,
      false
    );

    private final List<Route> routes;
    private final Map<String, Map<String, Route>> exactByMethod;
    private final Map<String, List<Route>> variableByMethod;
    private final List<Route> programmaticRoutes;
    private final List<RegisteredMiddleware> programmaticMiddlewares;
    private final List<Route> registrarRoutes;
    private final List<RegisteredMiddleware> registrarMiddlewares;
    private final List<RegisteredMiddleware> allMiddlewares;
    private final List<MiddlewareHandler> chain;
    private final boolean hasVariableBodyRoutes;
    private final boolean hasVariableBlockingRoutes;
    private final boolean hasBlockingMiddleware;

    private RouteTable(
      final List<Route> routes,
      final Map<String, Map<String, Route>> exactByMethod,
      final Map<String, List<Route>> variableByMethod,
      final List<Route> programmaticRoutes,
      final List<RegisteredMiddleware> programmaticMiddlewares,
      final List<Route> registrarRoutes,
      final List<RegisteredMiddleware> registrarMiddlewares,
      final List<RegisteredMiddleware> allMiddlewares,
      final List<MiddlewareHandler> chain,
      final boolean hasVariableBodyRoutes,
      final boolean hasVariableBlockingRoutes,
      final boolean hasBlockingMiddleware
    ) {
      this.routes = routes;
      this.exactByMethod = exactByMethod;
      this.variableByMethod = variableByMethod;
      this.programmaticRoutes = programmaticRoutes;
      this.programmaticMiddlewares = programmaticMiddlewares;
      this.registrarRoutes = registrarRoutes;
      this.registrarMiddlewares = registrarMiddlewares;
      this.allMiddlewares = allMiddlewares;
      this.chain = chain;
      this.hasVariableBodyRoutes = hasVariableBodyRoutes;
      this.hasVariableBlockingRoutes = hasVariableBlockingRoutes;
      this.hasBlockingMiddleware = hasBlockingMiddleware;
    }

    private static final class Builder {

      private final List<Route> programmaticRoutes = new ArrayList<>();
      private final List<RegisteredMiddleware> programmaticMiddlewares = new ArrayList<>();
      private final List<Route> registrarRoutes = new ArrayList<>();
      private final List<RegisteredMiddleware> registrarMiddlewares = new ArrayList<>();
      private final Map<String, Route> bySignature = new LinkedHashMap<>();
      private final Set<MiddlewareHandler> seenMiddlewares = Collections.newSetFromMap(new IdentityHashMap<>());

      private static Builder from(final RouteTable table) {
        final Builder builder = new Builder();
        for (final Route route : table.programmaticRoutes) {
          builder.addProgrammaticRoute(route);
        }
        for (final Route route : table.registrarRoutes) {
          builder.addRegistrarRoute(route);
        }
        for (final RegisteredMiddleware middleware : table.programmaticMiddlewares) {
          builder.addProgrammaticMiddleware(middleware);
        }
        for (final RegisteredMiddleware middleware : table.registrarMiddlewares) {
          builder.addRegistrarMiddleware(middleware);
        }
        return builder;
      }

      private void addProgrammaticRoute(final Route route) {
        this.claimSignature(route);
        this.programmaticRoutes.add(route);
      }

      private void addRegistrarRoute(final Route route) {
        this.claimSignature(route);
        this.registrarRoutes.add(route);
      }

      private void addProgrammaticMiddleware(final RegisteredMiddleware middleware) {
        if (this.seenMiddlewares.add(middleware.handler())) {
          this.programmaticMiddlewares.add(middleware);
        }
      }

      private void addRegistrarMiddleware(final RegisteredMiddleware middleware) {
        if (this.seenMiddlewares.add(middleware.handler())) {
          this.registrarMiddlewares.add(middleware);
        }
      }

      private void claimSignature(final Route route) {
        final Route existing = this.bySignature.putIfAbsent(route.signature(), route);
        if (existing != null) {
          throw new IllegalStateException(
            "Duplicate route '" + route.method() + " " + route.path()
              + "' conflicts with '" + existing.method() + " " + existing.path() + "'"
          );
        }
      }

      private RouteTable build() {
        final List<Route> combinedRoutes = new ArrayList<>(this.programmaticRoutes.size() + this.registrarRoutes.size());
        combinedRoutes.addAll(this.programmaticRoutes);
        combinedRoutes.addAll(this.registrarRoutes);

        final Map<String, Map<String, Route>> exactMutable = new HashMap<>();
        final Map<String, List<Route>> variableMutable = new HashMap<>();
        boolean varBody = false;
        boolean varBlocking = false;

        for (final Route route : combinedRoutes) {
          if (route.exact()) {
            exactMutable
              .computeIfAbsent(route.method(), ignored -> new HashMap<>())
              .put(route.path(), route);
          } else {
            variableMutable
              .computeIfAbsent(route.method(), ignored -> new ArrayList<>())
              .add(route);
            varBody |= route.readsBody();
            varBlocking |= route.blocking();
          }
        }

        final Map<String, Map<String, Route>> exactFrozen = new HashMap<>(exactMutable.size());
        for (final Map.Entry<String, Map<String, Route>> entry : exactMutable.entrySet()) {
          exactFrozen.put(entry.getKey(), Map.copyOf(entry.getValue()));
        }

        final Map<String, List<Route>> variableFrozen = new HashMap<>(variableMutable.size());
        for (final Map.Entry<String, List<Route>> entry : variableMutable.entrySet()) {
          variableFrozen.put(entry.getKey(), List.copyOf(entry.getValue()));
        }

        final List<RegisteredMiddleware> combinedMiddlewares = new ArrayList<>(
          this.programmaticMiddlewares.size() + this.registrarMiddlewares.size()
        );
        combinedMiddlewares.addAll(this.programmaticMiddlewares);
        combinedMiddlewares.addAll(this.registrarMiddlewares);

        boolean blockingMiddleware = false;
        for (final RegisteredMiddleware entry : combinedMiddlewares) {
          blockingMiddleware |= entry.blocking();
        }

        final List<MiddlewareHandler> sortedChain = combinedMiddlewares.stream()
          .sorted(Comparator.comparingInt(RegisteredMiddleware::priority))
          .map(RegisteredMiddleware::handler)
          .toList();

        return new RouteTable(
          List.copyOf(combinedRoutes),
          Map.copyOf(exactFrozen),
          Map.copyOf(variableFrozen),
          List.copyOf(this.programmaticRoutes),
          List.copyOf(this.programmaticMiddlewares),
          List.copyOf(this.registrarRoutes),
          List.copyOf(this.registrarMiddlewares),
          List.copyOf(combinedMiddlewares),
          sortedChain,
          varBody,
          varBlocking,
          blockingMiddleware
        );
      }
    }
  }
}
