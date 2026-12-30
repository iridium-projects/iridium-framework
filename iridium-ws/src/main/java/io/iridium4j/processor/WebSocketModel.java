package io.iridium4j.processor;

import io.iridium4j.WSController;
import io.iridium4j.annotation.OnClose;
import io.iridium4j.annotation.OnError;
import io.iridium4j.annotation.OnMessage;
import io.iridium4j.annotation.OnOpen;
import io.iridium4j.annotation.SendTo;
import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.code.Blocks;
import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.codegen.code.Types;
import io.iridium4j.codegen.model.Diagnostics;
import io.iridium4j.codegen.model.Elements;
import io.iridium4j.codegen.model.MergedAnnotation;
import io.iridium4j.codegen.model.MergedAnnotations;
import io.iridium4j.codegen.model.Mirrors;
import io.iridium4j.codegen.model.TypeMirrors;
import io.iridium4j.codegen.write.Registrar;
import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.condition.BeanConditions;
import io.iridium4j.core.condition.RequiresProperty;
import io.iridium4j.core.config.ConfigLookup;
import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.session.WebSocketHandshake;
import io.iridium4j.session.WebSocketSession;
import io.iridium4j.ws.WebSocketRegistrar;
import io.iridium4j.ws.WebSocketRouter;

import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Builds the generated WebSocket registrar from {@link WSController}-annotated
 * types.
 *
 * <p>It maps {@code @OnOpen}, {@code @OnClose}, {@code @OnError} and
 * {@code @OnMessage} methods (including composed stereotypes) to endpoint
 * handler registrations, supporting dynamic {@code ${...}} paths and
 * {@link RequiresProperty} guards.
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
    final Set<TypeElement> roots = new LinkedHashSet<>();
    collectRound(processing, controllers, roots);
    emit(processing, controllers, roots);
  }

  /**
   * Collects {@link WSController} types (including composed stereotypes and
   * nested static classes) and root types from the current round.
   *
   * @param processing  the current processing context
   * @param controllers accumulator for discovered controllers
   * @param roots       accumulator for originating root types
   */
  public static void collectRound(
    final Processing processing,
    final Set<TypeElement> controllers,
    final Set<TypeElement> roots
  ) {
    roots.addAll(Elements.rootTypes(
      processing.round(),
      ElementKind.CLASS,
      ElementKind.RECORD,
      ElementKind.INTERFACE
    ));

    for (final TypeElement type : Elements.allTypes(
      processing.round(),
      ElementKind.CLASS,
      ElementKind.INTERFACE
    )) {
      if (isWsController(processing, type)) {
        final Set<Modifier> modifiers = type.getModifiers() == null ? Set.of() : type.getModifiers();
        final boolean nestedNonStatic = type.getNestingKind() != null
          && type.getNestingKind().isNested()
          && type.getKind() == ElementKind.CLASS
          && !modifiers.contains(Modifier.STATIC);
        if (nestedNonStatic) {
          Diagnostics.error(
            processing.messager(),
            type,
            "Nested @WSController class '" + type.getQualifiedName() + "' must be static"
          );
          continue;
        }
        if (type.getKind() == ElementKind.INTERFACE || !modifiers.contains(Modifier.ABSTRACT)) {
          controllers.add(type);
        }
      }
    }
  }

  /**
   * Writes the generated {@link WebSocketRegistrar} for all collected
   * controllers.
   *
   * @param processing  the current processing context
   * @param controllers collected controllers
   * @param roots       originating root types
   */
  public static void emit(
    final Processing processing,
    final Set<TypeElement> controllers,
    final Collection<TypeElement> roots
  ) {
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

    final List<TypeElement> sorted = controllers.stream()
      .sorted(Comparator.comparing(type -> type.getQualifiedName().toString()))
      .toList();

    for (final TypeElement controller : sorted) {
      final String path = controllerPath(processing, controller);
      for (final ExecutableElement method : handlerMethods(controller)) {
        emitMethod(processing, registrar, controller, method, path);
      }
    }

    if (registrar.empty()) {
      return;
    }

    final List<TypeElement> rootList = List.copyOf(roots);
    registrar.write(
      processing,
      Elements.generatedPackage(processing, rootList, "ws"),
      rootList.toArray(new Element[0])
    );
  }

  private static boolean isWsController(final Processing processing, final TypeElement type) {
    return MergedAnnotations.from(processing, type).isPresent(WSController.class)
      || type.getAnnotation(WSController.class) != null
      || Mirrors.of(type, WSController.class) != null;
  }

  private static String controllerPath(final Processing processing, final TypeElement controller) {
    final Optional<MergedAnnotation> merged = MergedAnnotations.from(processing, controller).get(WSController.class);
    if (merged.isPresent()) {
      return merged.get().string("value", "");
    }
    return Mirrors.string(controller, WSController.class, "value", "");
  }

  private static void emitMethod(
    final Processing processing,
    final Registrar registrar,
    final TypeElement controller,
    final ExecutableElement method,
    final String path
  ) {
    final MergedAnnotations methodAnns = MergedAnnotations.from(processing, method);
    if (methodAnns.isPresent(OnOpen.class) || Mirrors.of(method, OnOpen.class) != null) {
      open(processing, registrar, controller, method, path);
      return;
    }

    if (methodAnns.isPresent(OnClose.class) || Mirrors.of(method, OnClose.class) != null) {
      close(processing, registrar, controller, method, path);
      return;
    }

    if (methodAnns.isPresent(OnError.class) || Mirrors.of(method, OnError.class) != null) {
      error(processing, registrar, controller, method, path);
      return;
    }

    final TypeMirror message = messageType(processing, method, methodAnns);
    if (message != null) {
      message(processing, registrar, controller, method, methodAnns, path, message);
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
    final Expr registerCall = endpoint(registrar, path).invoke(
      "onOpen", Expr.lambda(List.of(SESSION), invocation));
    emitRegistration(processing, registrar, controller, method, registerCall);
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
    final Expr registerCall = endpoint(registrar, path).invoke(
      "onClose", Expr.lambda(List.of(SESSION, STATUS, REASON), invocation));
    emitRegistration(processing, registrar, controller, method, registerCall);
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
    final Expr registerCall = endpoint(registrar, path).invoke(
      "onError", Expr.lambda(List.of(SESSION, ERROR), invocation));
    emitRegistration(processing, registrar, controller, method, registerCall);
  }

  private static void message(
    final Processing processing,
    final Registrar registrar,
    final TypeElement controller,
    final ExecutableElement method,
    final MergedAnnotations methodAnns,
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

    final Optional<MergedAnnotation> mergedSendTo = methodAnns.get(SendTo.class);
    final String target;
    if (mergedSendTo.isPresent()) {
      target = mergedSendTo.get().string("value", "");
    } else {
      final AnnotationMirror sendTo = Mirrors.of(method, SendTo.class);
      target = sendTo == null ? "" : Mirrors.string(sendTo, "value", "");
    }

    final Expr registerCall = endpoint(registrar, path).invoke(
      returnsVoid ? "onVoidMessage" : "onMessage",
      Exprs.classLit(Types.of(message)), Exprs.lit(target), lambda);
    emitRegistration(processing, registrar, controller, method, registerCall);
  }

  private static void emitRegistration(
    final Processing processing,
    final Registrar registrar,
    final TypeElement controller,
    final ExecutableElement method,
    final Expr registerCall
  ) {
    final Optional<Expr> condition = buildPropertyCondition(
      processing,
      controller,
      method,
      registrar.secondParameter()
    );
    if (condition.isPresent()) {
      registrar.add(Blocks.ifThen(condition.get(), Blocks.expr(registerCall)));
    } else {
      registrar.line(registerCall);
    }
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
    for (final MergedAnnotation prop : MergedAnnotations.from(processing, element).all(RequiresProperty.class)) {
      final String name = !prop.string("name", "").isBlank()
        ? prop.string("name", "").trim()
        : prop.string("value", "").trim();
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
  }

  private static Expr endpoint(final Registrar registrar, final String path) {
    final Expr pathExpr = path != null && path.contains("${")
      ? Exprs.invokeStatic(ConfigLookup.class, "resolvePlaceholders", registrar.secondParameter(), Exprs.lit(path))
      : Exprs.lit(path);
    return registrar.pool().invoke("endpoint", pathExpr);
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

  private static TypeMirror messageType(
    final Processing processing,
    final ExecutableElement method,
    final MergedAnnotations methodAnns
  ) {
    final Optional<MergedAnnotation> mergedOnMessage = methodAnns.get(OnMessage.class);
    if (mergedOnMessage.isPresent()) {
      final Optional<TypeMirror> type = mergedOnMessage.get().typeMirror("value");
      if (type.isPresent() && type.get().getKind() != TypeKind.VOID) {
        return type.get();
      }
    }

    final AnnotationMirror onMessage = Mirrors.of(method, OnMessage.class);
    if (onMessage != null) {
      final TypeMirror type = annotationType(processing, onMessage);
      if (type != null) {
        return type;
      }
    }

    for (final VariableElement parameter : method.getParameters()) {
      final Optional<MergedAnnotation> paramMerged = MergedAnnotations.from(processing, parameter).get(OnMessage.class);
      if (paramMerged.isPresent()) {
        final Optional<TypeMirror> type = paramMerged.get().typeMirror("value");
        if (type.isEmpty() || type.get().getKind() == TypeKind.VOID) {
          Diagnostics.error(processing.messager(), parameter, "@OnMessage value must be a message type");
          return null;
        }
        return type.get();
      }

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
