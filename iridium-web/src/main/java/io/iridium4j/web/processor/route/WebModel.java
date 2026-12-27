package io.iridium4j.web.processor.route;

import io.iridium4j.codegen.model.Diagnostics;
import io.iridium4j.codegen.model.Elements;
import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.write.Registrar;
import io.iridium4j.codegen.model.TypeMirrors;
import io.iridium4j.codegen.code.Types;
import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.component.Component;
import io.iridium4j.core.component.Middleware;
import io.iridium4j.web.controller.RestController;
import io.iridium4j.web.middleware.MiddlewareHandler;
import io.iridium4j.web.router.Router;
import io.iridium4j.web.webserver.WebRegistrar;

import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Generates the {@link WebRegistrar} that wires controllers and middleware into
 * a {@link Router}.
 */
public final class WebModel {

  private WebModel() {
  }

  /**
   * Scans the current round for {@link RestController} types and middleware,
   * then writes their registration code.
   *
   * @param processing the annotation-processing context
   */
  public static void generate(final Processing processing) {
    final Set<TypeElement> controllers = new LinkedHashSet<>();
    final Set<TypeElement> middlewares = new LinkedHashSet<>();

    for (final TypeElement type : Elements.rootTypes(processing.round(), ElementKind.CLASS, ElementKind.INTERFACE)) {
      if (type.getAnnotation(RestController.class) != null) {
        controllers.add(type);
      }

      if (type.getKind() == ElementKind.CLASS
        && type.getAnnotation(Middleware.class) != null
        && TypeMirrors.isAssignable(processing.types(), processing.elements(), type.asType(), MiddlewareHandler.class)) {
        middlewares.add(type);
      }
    }

    if (controllers.isEmpty() && middlewares.isEmpty()) {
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

    use(middlewares, routes, processing, registrar);
    register(controllers, routes, registrar);

    registrar.write(
      processing.filer(),
      Elements.generatedPackage(processing, roots, "web"),
      roots.toArray(new TypeElement[0])
    );
  }

  private static void use(
    final Set<TypeElement> middlewares,
    final RouteWriter routes,
    final Processing processing,
    final Registrar registrar
  ) {
    for (final TypeElement middleware : middlewares) {
      final ExecutableElement constructor = routes.resolveConstructor(middleware).orElse(null);
      if (constructor == null) {
        continue;
      }

      final var annotation = middleware.getAnnotation(Middleware.class);

      if (annotation == null) {
        Diagnostics.error(processing.messager(), middleware, "middleware annotation is missing");
        continue;
      }

      registrar.line(registrar.pool().invoke(
        "use",
        Exprs.new_(Types.of(middleware.asType()), routes.args(constructor, processing, registrar.secondParameter())),
        Exprs.lit(RouteWriter.isBlocking(middleware)),
        Exprs.lit(annotation.priority()))
      );
    }
  }

  private static void register(final Set<TypeElement> controllers, final RouteWriter routes, final Registrar registrar) {
    for (final TypeElement controller : controllers) {
      final String prefix = routes.prefixOf(controller);
      for (final ExecutableElement method : RouteWriter.handlerMethods(controller)) {
        routes.mappingOf(method).ifPresent(mapping -> registrar.nest(nested -> routes.routeHandler(
          nested, controller, method, registrar.secondParameter()
        ).ifPresent(handler -> registrar.line(registrar.pool().invoke(
          "register",
          Exprs.lit(mapping.httpMethod()),
          Exprs.lit(RouteWriter.resolvePath(prefix, mapping.path())),
          handler
        )))));
      }
    }
  }
}
