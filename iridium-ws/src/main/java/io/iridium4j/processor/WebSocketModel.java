package io.iridium4j.processor;

import io.iridium4j.WSController;
import io.iridium4j.annotation.OnClose;
import io.iridium4j.annotation.OnError;
import io.iridium4j.annotation.OnMessage;
import io.iridium4j.annotation.OnOpen;
import io.iridium4j.annotation.SendTo;
import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.codegen.code.Types;
import io.iridium4j.codegen.model.Diagnostics;
import io.iridium4j.codegen.model.Elements;
import io.iridium4j.codegen.model.Mirrors;
import io.iridium4j.codegen.model.TypeMirrors;
import io.iridium4j.codegen.write.Registrar;
import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.session.WebSocketHandshake;
import io.iridium4j.session.WebSocketSession;
import io.iridium4j.ws.WebSocketRegistrar;
import io.iridium4j.ws.WebSocketRouter;

import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Builds the generated WebSocket registrar from {@link WSController}-annotated
 * types.
 *
 * <p>It maps {@code @OnOpen}, {@code @OnClose}, {@code @OnError} and
 * {@code @OnMessage} methods to endpoint handler registrations, reporting
 * diagnostics for unsupported signatures.
 */
public final class WebSocketModel {

  private static final String SESSION = "session";
  private static final String MESSAGE = "message";
  private static final String STATUS = "status";
  private static final String REASON = "reason";
  private static final String ERROR = "error";

  private WebSocketModel() {
  }

  /**
   * Generates a {@link WebSocketRegistrar} that wires annotated controller
   * methods into a {@link WebSocketRouter}.
   *
   * <p>When no controllers or handler methods are found, nothing is written.
   *
   * @param processing the current processing context
   */
  public static void generate(final Processing processing) {
    final Set<TypeElement> controllers = new LinkedHashSet<>();
    for (final TypeElement type : Elements.rootTypes(
      processing.round(), ElementKind.CLASS, ElementKind.INTERFACE)) {
      if (Mirrors.of(type, WSController.class) != null) {
        controllers.add(type);
      }
    }

    if (controllers.isEmpty()) {
      return;
    }

    final Registrar registrar = Registrar.of(
      "WebSocketRegistrarGenerated",
      WebSocketRegistrar.class,
      WebSocketRouter.class,
      "router",
      BeanPool.class,
      "pool",
      "iridium-ws"
    );

    for (final TypeElement controller : controllers) {
      final String path = Mirrors.string(controller, WSController.class, "value", "");
      for (final ExecutableElement method : handlerMethods(controller)) {
        emit(processing, registrar, controller, method, path);
      }
    }

    if (registrar.empty()) {
      return;
    }

    final var roots = Elements.rootTypes(
      processing.round(), ElementKind.CLASS, ElementKind.RECORD, ElementKind.INTERFACE);
    registrar.write(
      processing.filer(),
      Elements.generatedPackage(processing, roots, "ws"),
      roots.toArray(new Element[0])
    );
  }

  private static void emit(
    final Processing processing,
    final Registrar registrar,
    final TypeElement controller,
    final ExecutableElement method,
    final String path
  ) {
    if (Mirrors.of(method, OnOpen.class) != null) {
      open(processing, registrar, controller, method, path);
      return;
    }

    if (Mirrors.of(method, OnClose.class) != null) {
      close(processing, registrar, controller, method, path);
      return;
    }

    if (Mirrors.of(method, OnError.class) != null) {
      error(processing, registrar, controller, method, path);
      return;
    }

    final TypeMirror message = messageType(processing, method);
    if (message != null) {
      message(processing, registrar, controller, method, path, message);
    }
  }

  private static void open(
    final Processing processing,
    final Registrar registrar,
    final TypeElement controller,
    final ExecutableElement method,
    final String path
  ) {
    final List<Expr> arguments = new ArrayList<>();
    for (final VariableElement parameter : method.getParameters()) {
      final TypeMirror type = parameter.asType();
      if (isSession(processing, type)) {
        arguments.add(Exprs.name(SESSION).cast(Types.of(type)));
        continue;
      }
      if (isHandshake(processing, type)) {
        arguments.add(Exprs.name(SESSION).invoke("handshake"));
        continue;
      }

      Diagnostics.error(
        processing.messager(),
        parameter,
        "@OnOpen parameters must be WebSocketSession or WebSocketHandshake, but found " + type
      );
      return;
    }

    final Expr invocation = invoke(registrar, controller, method, arguments);
    registrar.line(endpoint(registrar, path).invoke(
      "onOpen", Expr.lambda(List.of(SESSION), invocation)));
  }

  private static void close(
    final Processing processing,
    final Registrar registrar,
    final TypeElement controller,
    final ExecutableElement method,
    final String path
  ) {
    final List<Expr> arguments = new ArrayList<>();
    for (final VariableElement parameter : method.getParameters()) {
      final TypeMirror type = parameter.asType();

      if (isSession(processing, type)) {
        arguments.add(Exprs.name(SESSION).cast(Types.of(type)));
      } else if (isHandshake(processing, type)) {
        arguments.add(Exprs.name(SESSION).invoke("handshake"));
      } else if (isInt(type)) {
        arguments.add(Exprs.name(STATUS));
      } else if (TypeMirrors.isString(processing.types(), type)) {
        arguments.add(Exprs.name(REASON));
      } else {
        Diagnostics.error(
          processing.messager(),
          parameter,
          "@OnClose parameters must be WebSocketSession, WebSocketHandshake, int, or String, but found " + type
        );
        return;
      }
    }

    final Expr invocation = invoke(registrar, controller, method, arguments);
    registrar.line(endpoint(registrar, path).invoke(
      "onClose", Expr.lambda(List.of(SESSION, STATUS, REASON), invocation)));
  }

  private static void error(
    final Processing processing,
    final Registrar registrar,
    final TypeElement controller,
    final ExecutableElement method,
    final String path
  ) {
    final List<Expr> arguments = new ArrayList<>();
    for (final VariableElement parameter : method.getParameters()) {
      final TypeMirror type = parameter.asType();

      if (isSession(processing, type)) {
        arguments.add(Exprs.name(SESSION).cast(Types.of(type)));
      } else if (isHandshake(processing, type)) {
        arguments.add(Exprs.name(SESSION).invoke("handshake"));
      } else if (isThrowable(processing, type)) {
        arguments.add(Exprs.name(ERROR).cast(Types.of(type)));
      } else {
        Diagnostics.error(
          processing.messager(),
          parameter,
          "@OnError parameters must be WebSocketSession, WebSocketHandshake, or Throwable, but found " + type
        );
        return;
      }
    }

    final Expr invocation = invoke(registrar, controller, method, arguments);
    registrar.line(endpoint(registrar, path).invoke(
      "onError", Expr.lambda(List.of(SESSION, ERROR), invocation)));
  }

  private static void message(
    final Processing processing,
    final Registrar registrar,
    final TypeElement controller,
    final ExecutableElement method,
    final String path,
    final TypeMirror message
  ) {
    final List<Expr> arguments = new ArrayList<>();
    for (final VariableElement parameter : method.getParameters()) {
      final TypeMirror type = parameter.asType();

      if (isSession(processing, type)) {
        arguments.add(Exprs.name(SESSION).cast(Types.of(type)));
      } else if (isHandshake(processing, type)) {
        arguments.add(Exprs.name(SESSION).invoke("handshake"));
      } else if (processing.types().isAssignable(message, type)) {
        arguments.add(Exprs.name(MESSAGE).cast(Types.of(type)));
      } else {
        Diagnostics.error(
          processing.messager(),
          parameter,
          "@OnMessage parameters must be WebSocketSession, WebSocketHandshake, or " + message + ", but found " + type
        );
        return;
      }
    }

    final Expr invocation = invoke(registrar, controller, method, arguments);
    final boolean returnsVoid = method.getReturnType().getKind() == TypeKind.VOID;
    final Expr lambda = Expr.lambda(List.of(SESSION, MESSAGE), invocation);

    final AnnotationMirror sendTo = Mirrors.of(method, SendTo.class);
    final String target = sendTo == null ? "" : Mirrors.string(sendTo, "value", "");

    registrar.line(endpoint(registrar, path).invoke(
      returnsVoid ? "onVoidMessage" : "onMessage",
      Exprs.classLit(Types.of(message)), Exprs.lit(target), lambda));
  }

  private static Expr endpoint(final Registrar registrar, final String path) {
    return registrar.pool().invoke("endpoint", Exprs.lit(path));
  }

  private static Expr invoke(
    final Registrar registrar,
    final TypeElement controller,
    final ExecutableElement method,
    final List<Expr> arguments
  ) {
    final Expr bean = registrar.secondParameter()
      .invoke("get", Exprs.classLit(Types.of(controller.asType())));

    return Exprs.invoke(bean, method.getSimpleName().toString(), arguments);
  }

  private static TypeMirror messageType(final Processing processing, final ExecutableElement method) {
    final AnnotationMirror onMessage = Mirrors.of(method, OnMessage.class);
    if (onMessage != null) {
      final TypeMirror type = annotationType(processing, onMessage);
      if (type != null) {
        return type;
      }
    }

    for (final VariableElement parameter : method.getParameters()) {
      final AnnotationMirror mirror = Mirrors.of(parameter, OnMessage.class);
      if (mirror != null) {
        final TypeMirror type = annotationType(processing, mirror);
        if (type == null) {
          Diagnostics.error(processing.messager(), parameter, "@OnMessage value must be a message type");
        }
        return type;
      }
    }

    return null;
  }

  private static TypeMirror annotationType(
    final Processing processing,
    final AnnotationMirror mirror
  ) {
    final Object value = Mirrors.member(processing.elements(), mirror, "value");
    return value instanceof final TypeMirror type && type.getKind() != TypeKind.VOID ? type : null;
  }

  private static boolean isSession(final Processing processing, final TypeMirror type) {
    final TypeElement session = processing.elements().getTypeElement(WebSocketSession.class.getName());
    return session != null && processing.types().isAssignable(type, session.asType());
  }

  private static boolean isHandshake(final Processing processing, final TypeMirror type) {
    return TypeMirrors.isSame(processing.types(), processing.elements(), type, WebSocketHandshake.class);
  }

  private static boolean isThrowable(final Processing processing, final TypeMirror type) {
    final TypeElement throwable = processing.elements().getTypeElement(Throwable.class.getName());
    return throwable != null && processing.types().isAssignable(type, throwable.asType());
  }

  private static boolean isInt(final TypeMirror type) {
    return type.getKind() == TypeKind.INT || type.getKind() == TypeKind.LONG
      || "java.lang.Integer".contentEquals(type.toString())
      || "java.lang.Long".contentEquals(type.toString());
  }

  private static List<ExecutableElement> handlerMethods(final TypeElement controller) {
    final List<ExecutableElement> methods = new ArrayList<>();
    for (final Element enclosed : controller.getEnclosedElements()) {
      if (enclosed.getKind() == ElementKind.METHOD) {
        methods.add((ExecutableElement) enclosed);
      }
    }

    return methods;
  }
}
