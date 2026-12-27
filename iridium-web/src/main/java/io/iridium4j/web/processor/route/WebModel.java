package io.iridium4j.web.processor.route;

import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.Register;
import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.codegen.model.Diagnostics;
import io.iridium4j.codegen.model.Elements;
import io.iridium4j.codegen.model.Mirrors;
import io.iridium4j.codegen.model.TypeMirrors;
import io.iridium4j.codegen.write.Registrar;
import io.iridium4j.core.bean.Bean;
import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.component.Middleware;
import io.iridium4j.web.controller.RestController;
import io.iridium4j.web.middleware.MiddlewareHandler;
import io.iridium4j.web.router.Route;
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

    for (final Element root : processing.round().getRootElements()) {
      if (root instanceof final TypeElement type) {
        collect(type, false, processing, controllers, typeMiddlewares, beanMiddlewares);
      }
    }

    if (controllers.isEmpty() && typeMiddlewares.isEmpty() && beanMiddlewares.isEmpty()) {
      return;
    }

    final var roots = Elements.rootTypes(
      processing.round(),
      ElementKind.CLASS,
      ElementKind.RECORD,
      ElementKind.INTERFACE
    );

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

    registrar.write(
      processing.filer(),
      Elements.generatedPackage(processing, roots, "web"),
      roots.toArray(new TypeElement[0])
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

    final boolean isRestController = type.getAnnotation(RestController.class) != null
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

    final boolean hasMiddleware = type.getAnnotation(Middleware.class) != null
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
      && isRegisteredBean(type, processing)) {
      typeMiddlewares.add(type);
    }

    final List<? extends Element> enclosed = type.getEnclosedElements();
    if (enclosed == null || enclosed.isEmpty()) {
      return;
    }

    for (final Element member : enclosed) {
      if (member instanceof final ExecutableElement method && member.getKind() == ElementKind.METHOD) {
        final boolean isBean = method.getAnnotation(Bean.class) != null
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

  private static boolean isRegisteredBean(final TypeElement type, final Processing processing) {
    if (Mirrors.meta(type, Register.class) != null) {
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

      final String beanName = Elements.decapitalize(middleware.getSimpleName().toString());
      final int priority = priorityOf(middleware, processing);
      final boolean blocking = RouteWriter.isBlocking(middleware);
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

  private static int priorityOf(final Element element, final Processing processing) {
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
        final Middleware onReturn = returnType.get().getAnnotation(Middleware.class);
        if (onReturn != null) {
          return onReturn.priority();
        }
      }
    }

    return 0;
  }

  private static boolean isBeanMethodBlocking(final ExecutableElement method, final Processing processing) {
    if (RouteWriter.isBlocking(method)) {
      return true;
    }

    if (method.getReturnType() == null) {
      return false;
    }

    return TypeMirrors.asTypeElement(processing.types(), method.getReturnType())
      .map(RouteWriter::isBlocking)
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

        registered = true;
        registrar.nest(nested -> routes.routeHandler(
          nested,
          controller,
          method,
          registrar.secondParameter()
        ).ifPresent(handler -> registrar.line(registrar.pool().invoke(
          "register",
          Exprs.lit(mapping.httpMethod()),
          Exprs.lit(resolvedPath),
          handler
        ))));
      }
    }

    return registered;
  }

  private record MiddlewareTarget(String beanName, boolean blocking, int priority, String sortKey) {
  }
}
