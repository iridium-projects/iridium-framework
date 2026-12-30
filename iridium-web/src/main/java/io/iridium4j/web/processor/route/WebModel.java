package io.iridium4j.web.processor.route;

import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.Register;
import io.iridium4j.codegen.code.Blocks;
import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.codegen.model.Diagnostics;
import io.iridium4j.codegen.model.Elements;
import io.iridium4j.codegen.model.MergedAnnotation;
import io.iridium4j.codegen.model.MergedAnnotations;
import io.iridium4j.codegen.model.Mirrors;
import io.iridium4j.codegen.model.TypeMirrors;
import io.iridium4j.codegen.write.Registrar;
import io.iridium4j.core.bean.Bean;
import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.component.Middleware;
import io.iridium4j.core.condition.BeanConditions;
import io.iridium4j.core.condition.RequiresProperty;
import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.web.controller.RestController;
import io.iridium4j.web.middleware.MiddlewareHandler;
import io.iridium4j.web.router.Route;
import io.iridium4j.web.router.RoutePaths;
import io.iridium4j.web.router.Router;
import io.iridium4j.web.webserver.WebRegistrar;

import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.TypeMirror;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Generates the {@link WebRegistrar} that wires controllers and middleware
 * beans into a {@link Router}.
 */
public final class WebModel {

  private WebModel() {
  }

  /**
   * Scans the current round for {@link RestController} types and middleware
   * beans, then writes their registration code.
   *
   * @param processing the annotation-processing context
   */
  public static void generate(final Processing processing) {
    generate(processing, new LinkedHashMap<>());
  }

  /**
   * Scans the current round for {@link RestController} types and middleware
   * beans, tracking canonical route signatures in {@code claimedRoutes} across
   * processing rounds.
   *
   * @param processing    the annotation-processing context
   * @param claimedRoutes map of canonical route signatures to declaring origin
   */
  public static void generate(
    final Processing processing,
    final Map<String, String> claimedRoutes
  ) {
    final Set<TypeElement> controllers = new LinkedHashSet<>();
    final Set<TypeElement> typeMiddlewares = new LinkedHashSet<>();
    final Set<ExecutableElement> beanMiddlewares = new LinkedHashSet<>();
    final Set<TypeElement> roots = new LinkedHashSet<>();

    collectRound(processing, controllers, typeMiddlewares, beanMiddlewares, roots);
    emit(processing, controllers, typeMiddlewares, beanMiddlewares, roots, claimedRoutes);
  }

  /**
   * Collects {@link RestController} types, middleware types, {@code @Bean}
   * middleware factory methods, and root types from the current round into the
   * supplied accumulator sets.
   *
   * @param processing      the annotation-processing context
   * @param controllers     accumulator for discovered controller types
   * @param typeMiddlewares accumulator for discovered middleware types
   * @param beanMiddlewares accumulator for discovered {@code @Bean} middleware methods
   * @param roots           accumulator for root types used as originating elements
   */
  public static void collectRound(
    final Processing processing,
    final Set<TypeElement> controllers,
    final Set<TypeElement> typeMiddlewares,
    final Set<ExecutableElement> beanMiddlewares,
    final Set<TypeElement> roots
  ) {
    final Set<? extends Element> roundRoots = processing.round().getRootElements();
    if (roundRoots != null) {
      for (final Element root : roundRoots) {
        if (root instanceof final TypeElement type) {
          final ElementKind kind = type.getKind();
          if (kind == ElementKind.CLASS || kind == ElementKind.RECORD || kind == ElementKind.INTERFACE) {
            roots.add(type);
          }
          collect(type, false, processing, controllers, typeMiddlewares, beanMiddlewares);
        }
      }
    }
  }

  /**
   * Emits the generated {@link WebRegistrar} for all accumulated controllers
   * and middlewares.
   *
   * @param processing      the annotation-processing context
   * @param controllers     accumulated controller types
   * @param typeMiddlewares accumulated middleware types
   * @param beanMiddlewares accumulated {@code @Bean} middleware factory methods
   * @param roots           originating root types
   * @param claimedRoutes   map tracking canonical static route signatures
   */
  public static void emit(
    final Processing processing,
    final Set<TypeElement> controllers,
    final Set<TypeElement> typeMiddlewares,
    final Set<ExecutableElement> beanMiddlewares,
    final Collection<TypeElement> roots,
    final Map<String, String> claimedRoutes
  ) {
    if (controllers.isEmpty() && typeMiddlewares.isEmpty() && beanMiddlewares.isEmpty()) {
      return;
    }

    final var routes = new RouteWriter(processing);
    final Registrar registrar = Registrar.of(
      "WebRegistrarGenerated",
      WebRegistrar.class,
      Router.class,
      "router",
      BeanPool.class,
      "pool",
      "iridium-web"
    );

    final List<TypeElement> sortedControllers = controllers.stream()
      .sorted(Comparator.comparing(type -> type.getQualifiedName().toString()))
      .toList();

    final boolean hasMiddlewares = use(typeMiddlewares, beanMiddlewares, routes, processing, registrar);
    final boolean hasRoutes = register(sortedControllers, routes, processing, registrar, claimedRoutes);

    if (!hasMiddlewares && !hasRoutes) {
      return;
    }

    final List<TypeElement> rootList = List.copyOf(roots);
    registrar.write(
      processing,
      Elements.generatedPackage(processing, rootList, "web"),
      rootList.toArray(new Element[0])
    );
  }

  private static void collect(
    final TypeElement type,
    final boolean nested,
    final Processing processing,
    final Set<TypeElement> controllers,
    final Set<TypeElement> typeMiddlewares,
    final Set<ExecutableElement> beanMiddlewares
  ) {
    final Set<Modifier> modifiers = type.getModifiers() == null ? Set.of() : type.getModifiers();
    final boolean nonStaticNestedClass = nested
      && type.getKind() == ElementKind.CLASS
      && !modifiers.contains(Modifier.STATIC);

    final MergedAnnotations typeAnnotations = MergedAnnotations.from(processing, type);
    final boolean isRestController = typeAnnotations.isPresent(RestController.class)
      || type.getAnnotation(RestController.class) != null
      || Mirrors.of(type, RestController.class) != null;
    if (isRestController) {
      if (nonStaticNestedClass) {
        Diagnostics.error(
          processing.messager(),
          type,
          "Nested @RestController class '" + type.getQualifiedName() + "' must be static"
        );
      } else if (type.getKind() == ElementKind.INTERFACE
        || (type.getKind() == ElementKind.CLASS && !modifiers.contains(Modifier.ABSTRACT))) {
        controllers.add(type);
      }
    }

    final boolean hasMiddleware = typeAnnotations.isPresent(Middleware.class)
      || type.getAnnotation(Middleware.class) != null
      || Mirrors.of(type, Middleware.class) != null;
    final boolean isMiddlewareHandler = type.asType() != null
      && TypeMirrors.isAssignable(processing.types(), processing.elements(), type.asType(), MiddlewareHandler.class);

    if (hasMiddleware) {
      if (nonStaticNestedClass) {
        Diagnostics.error(
          processing.messager(),
          type,
          "Nested @Middleware class '" + type.getQualifiedName() + "' must be static"
        );
      } else if (type.getKind() != ElementKind.CLASS || modifiers.contains(Modifier.ABSTRACT)) {
        Diagnostics.error(
          processing.messager(),
          type,
          "@Middleware type '" + type.getQualifiedName() + "' must be a concrete class"
        );
      } else if (!isMiddlewareHandler) {
        Diagnostics.error(
          processing.messager(),
          type,
          "@Middleware class '" + type.getQualifiedName() + "' must implement MiddlewareHandler"
        );
      } else {
        typeMiddlewares.add(type);
      }
    } else if (isMiddlewareHandler
      && type.getKind() == ElementKind.CLASS
      && !modifiers.contains(Modifier.ABSTRACT)
      && !nonStaticNestedClass
      && isRegisteredBean(type, typeAnnotations, processing)) {
      typeMiddlewares.add(type);
    }

    final List<? extends Element> enclosed = type.getEnclosedElements();
    if (enclosed == null || enclosed.isEmpty()) {
      return;
    }

    for (final Element member : enclosed) {
      if (member instanceof final ExecutableElement method && member.getKind() == ElementKind.METHOD) {
        final boolean isBean = MergedAnnotations.from(processing, method).isPresent(Bean.class)
          || method.getAnnotation(Bean.class) != null
          || Mirrors.of(method, Bean.class) != null;
        if (isBean
          && method.getReturnType() != null
          && TypeMirrors.isAssignable(
            processing.types(),
            processing.elements(),
            method.getReturnType(),
            MiddlewareHandler.class
          )) {
          beanMiddlewares.add(method);
        }
      } else if (member instanceof final TypeElement nestedType) {
        collect(nestedType, true, processing, controllers, typeMiddlewares, beanMiddlewares);
      }
    }
  }

  private static boolean isRegisteredBean(
    final TypeElement type,
    final MergedAnnotations typeAnnotations,
    final Processing processing
  ) {
    if (typeAnnotations.isPresent(Register.class) || Mirrors.meta(type, Register.class) != null) {
      return true;
    }

    if (processing.types() == null || type.asType() == null) {
      return false;
    }

    final List<? extends TypeMirror> direct = processing.types().directSupertypes(type.asType());
    if (direct == null || direct.isEmpty()) {
      return false;
    }

    return Mirrors.inheritedMeta(processing.types(), type, Register.class, Register::inherited) != null;
  }

  private static boolean use(
    final Set<TypeElement> typeMiddlewares,
    final Set<ExecutableElement> beanMiddlewares,
    final RouteWriter routes,
    final Processing processing,
    final Registrar registrar
  ) {
    final List<MiddlewareTarget> targets = new ArrayList<>();

    for (final TypeElement middleware : typeMiddlewares) {
      final ExecutableElement constructor = routes.resolveConstructor(middleware).orElse(null);
      if (constructor == null) {
        continue;
      }

      final String beanName = middlewareBeanName(middleware, processing);
      final int priority = priorityOf(middleware, processing);
      final boolean blocking = RouteWriter.isBlocking(middleware, processing);
      targets.add(new MiddlewareTarget(beanName, blocking, priority, middleware.getQualifiedName().toString()));
    }

    for (final ExecutableElement method : beanMiddlewares) {
      final String beanName = method.getSimpleName().toString();
      final int priority = priorityOf(method, processing);
      final boolean blocking = isBeanMethodBlocking(method, processing);
      final String owner = method.getEnclosingElement() instanceof final TypeElement enclosing
        ? enclosing.getQualifiedName().toString()
        : "";
      targets.add(new MiddlewareTarget(beanName, blocking, priority, owner + "#" + beanName));
    }

    targets.sort(
      Comparator.comparingInt(MiddlewareTarget::priority)
        .thenComparing(MiddlewareTarget::sortKey)
    );

    for (final MiddlewareTarget target : targets) {
      registrar.line(registrar.pool().invoke(
        "useRegistered",
        registrar.secondParameter().invoke("get", Exprs.lit(target.beanName())),
        Exprs.lit(target.blocking()),
        Exprs.lit(target.priority())
      ));
    }

    return !targets.isEmpty();
  }

  private static String middlewareBeanName(final TypeElement middleware, final Processing processing) {
    final Optional<MergedAnnotation> register = MergedAnnotations.from(processing, middleware).get(Register.class);
    if (register.isPresent()) {
      final String explicit = register.get().string("value");
      if (!explicit.isBlank()) {
        return explicit.trim();
      }
    }
    return Elements.decapitalize(middleware.getSimpleName().toString());
  }

  private static int priorityOf(final Element element, final Processing processing) {
    final Optional<MergedAnnotation> merged = MergedAnnotations.from(processing, element).get(Middleware.class);
    if (merged.isPresent()) {
      return merged.get().integer("priority", 0);
    }

    final Middleware direct = element.getAnnotation(Middleware.class);
    if (direct != null) {
      return direct.priority();
    }

    final AnnotationMirror mirror = Mirrors.of(element, Middleware.class);
    if (mirror != null) {
      final Object value = Mirrors.memberValue(mirror, "priority");
      if (value instanceof final Integer priority) {
        return priority;
      }
    }

    if (element instanceof final ExecutableElement method && method.getReturnType() != null) {
      final Optional<TypeElement> returnType = TypeMirrors.asTypeElement(processing.types(), method.getReturnType());
      if (returnType.isPresent()) {
        final Optional<MergedAnnotation> mergedReturn = MergedAnnotations.from(processing, returnType.get()).get(Middleware.class);
        if (mergedReturn.isPresent()) {
          return mergedReturn.get().integer("priority", 0);
        }
        final Middleware onReturn = returnType.get().getAnnotation(Middleware.class);
        if (onReturn != null) {
          return onReturn.priority();
        }
      }
    }

    return 0;
  }

  private static boolean isBeanMethodBlocking(final ExecutableElement method, final Processing processing) {
    if (RouteWriter.isBlocking(method, processing)) {
      return true;
    }

    if (method.getReturnType() == null) {
      return false;
    }

    return TypeMirrors.asTypeElement(processing.types(), method.getReturnType())
      .map(type -> RouteWriter.isBlocking(type, processing))
      .orElse(false);
  }

  private static boolean register(
    final List<TypeElement> controllers,
    final RouteWriter routes,
    final Processing processing,
    final Registrar registrar,
    final Map<String, String> claimedRoutes
  ) {
    boolean registered = false;
    for (final TypeElement controller : controllers) {
      final String prefix = routes.prefixOf(controller);
      for (final ExecutableElement method : RouteWriter.handlerMethods(controller)) {
        final Optional<MethodMapping> maybeMapping = routes.mappingOf(method);
        if (maybeMapping.isEmpty()) {
          continue;
        }

        final MethodMapping mapping = maybeMapping.get();
        final boolean dynamicPath = prefix.contains("${") || mapping.path().contains("${");
        final Expr pathExpr;
        if (dynamicPath) {
          pathExpr = Exprs.invokeStatic(
            RoutePaths.class,
            "resolve",
            registrar.secondParameter(),
            Exprs.lit(prefix),
            Exprs.lit(mapping.path())
          );
        } else {
          final String resolvedPath = RouteWriter.resolvePath(prefix, mapping.path());
          final String signature = Route.canonicalSignature(mapping.httpMethod(), resolvedPath);
          final String origin = controller.getQualifiedName() + "#" + method.getSimpleName();
          final String existing = claimedRoutes.putIfAbsent(signature, origin);
          if (existing != null) {
            Diagnostics.error(
              processing.messager(),
              method,
              "Duplicate route '" + mapping.httpMethod() + " " + resolvedPath + "' conflicts with " + existing
            );
            continue;
          }
          pathExpr = Exprs.lit(resolvedPath);
        }

        final Optional<Expr> condition = buildPropertyCondition(
          processing,
          controller,
          method,
          registrar.secondParameter()
        );

        registered = true;
        registrar.nest(nested -> routes.routeHandler(
          nested,
          controller,
          method,
          registrar.secondParameter()
        ).ifPresent(handler -> {
          final Expr registerCall = registrar.pool().invoke(
            "register",
            Exprs.lit(mapping.httpMethod()),
            pathExpr,
            handler
          );
          if (condition.isPresent()) {
            registrar.add(Blocks.ifThen(condition.get(), Blocks.expr(registerCall)));
          } else {
            registrar.line(registerCall);
          }
        }));
      }
    }

    return registered;
  }

  private static Optional<Expr> buildPropertyCondition(
    final Processing processing,
    final TypeElement controller,
    final ExecutableElement method,
    final Expr poolExpr
  ) {
    final List<Expr> checks = new ArrayList<>();
    appendPropertyChecks(processing, controller, poolExpr, checks);
    appendPropertyChecks(processing, method, poolExpr, checks);

    if (checks.isEmpty()) {
      return Optional.empty();
    }

    Expr combined = checks.getFirst();
    for (int i = 1; i < checks.size(); i++) {
      combined = combined.and(checks.get(i));
    }
    return Optional.of(combined);
  }

  private static void appendPropertyChecks(
    final Processing processing,
    final Element element,
    final Expr poolExpr,
    final List<Expr> checks
  ) {
    final List<MergedAnnotation> annotations = MergedAnnotations.from(processing, element).all(RequiresProperty.class);
    if (!annotations.isEmpty()) {
      for (final MergedAnnotation prop : annotations) {
        final String name = resolvePropertyName(prop);
        if (name.isBlank()) {
          Diagnostics.error(processing.messager(), element, "@RequiresProperty must specify a non-blank property name");
          continue;
        }
        checks.add(Exprs.invokeStatic(
          BeanConditions.class,
          "matchesProperty",
          poolExpr,
          Expr.lit(name),
          Expr.lit(prop.string("havingValue", "")),
          Expr.lit(prop.bool("matchIfMissing", false))
        ));
      }
      return;
    }

    final RequiresProperty[] direct = element.getAnnotationsByType(RequiresProperty.class);
    if (direct != null) {
      for (final RequiresProperty prop : direct) {
        final String name = prop.name() != null && !prop.name().isBlank()
          ? prop.name().trim()
          : (prop.value() == null ? "" : prop.value().trim());
        if (name.isBlank()) {
          Diagnostics.error(processing.messager(), element, "@RequiresProperty must specify a non-blank property name");
          continue;
        }
        checks.add(Exprs.invokeStatic(
          BeanConditions.class,
          "matchesProperty",
          poolExpr,
          Expr.lit(name),
          Expr.lit(prop.havingValue()),
          Expr.lit(prop.matchIfMissing())
        ));
      }
    }
  }

  private static String resolvePropertyName(final MergedAnnotation annotation) {
    final String name = annotation.string("name", "");
    if (!name.isBlank()) {
      return name.trim();
    }
    return annotation.string("value", "").trim();
  }

  private record MiddlewareTarget(String beanName, boolean blocking, int priority, String sortKey) {
  }
}
