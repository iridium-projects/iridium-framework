package cc.asylum.iridium.event.processor;

import cc.asylum.forgery.expr.Expr;
import cc.asylum.forgery.model.TypeRef;
import cc.asylum.iridium.codegen.ServiceProvider;
import cc.asylum.iridium.codegen.bean.BeanContributor;
import cc.asylum.iridium.codegen.bean.BeanRegistration;
import cc.asylum.iridium.codegen.code.Exprs;
import cc.asylum.iridium.codegen.code.Types;
import cc.asylum.iridium.core.annotation.Internal;
import cc.asylum.iridium.event.Event;
import cc.asylum.iridium.event.EventBus;
import cc.asylum.iridium.event.EventDefinition;
import cc.asylum.iridium.event.EventHandler;
import cc.asylum.iridium.event.Subscribe;

import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Generates event definitions and handler wiring for {@code @Subscribe}
 * methods during annotation processing.
 */
@Internal
@ServiceProvider
public final class EventContributor implements BeanContributor {

  /**
   * Generates and registers a definition for each subscribed event type.
   *
   * @param registration the bean registration context
   */
  @Override
  public void contribute(final BeanRegistration registration) {
    final Map<TypeMirror, List<ExecutableElement>> byType = new HashMap<>();
    final Map<TypeMirror, TypeMirror> keys = new IdentityHashMap<>();
    for (final ExecutableElement method : registration.methods(Subscribe.class)) {
      final TypeMirror type = eventType(registration, method);
      if (type == null) {
        continue;
      }

      byType.computeIfAbsent(key(registration, keys, type), ignored -> new ArrayList<>()).add(method);
    }

    if (byType.isEmpty()) {
      return;
    }

    int id = 0;
    for (final Map.Entry<TypeMirror, List<ExecutableElement>> entry : byType.entrySet()) {
      final TypeMirror type = entry.getKey();
      final List<ExecutableElement> handlers = entry.getValue();
      final TypeRef eventType = Types.raw(type);
      final List<Expr> args = new ArrayList<>(handlers.size() + 2);
      args.add(Expr.lit(id++));
      args.add(Exprs.classLit(eventType));
      args.addAll(handlerExprs(registration, eventType, handlers));

      final Expr definition = Exprs.invokeStatic(EventDefinition.class, "of", args);
      registration.onReady(registration.get(EventBus.class).invoke("register", definition));
    }
  }

  private static TypeMirror eventType(final BeanRegistration registration, final ExecutableElement method) {
    if (registration.requireOwner(method, "Subscribe") == null) {
      return null;
    }

    if (!method.getModifiers().contains(Modifier.PUBLIC) || method.getModifiers().contains(Modifier.STATIC)) {
      registration.error(method, "@Subscribe methods must be public instance methods");
      return null;
    }

    if (method.getReturnType().getKind() != TypeKind.VOID) {
      registration.error(method, "@Subscribe methods must return void");
      return null;
    }

    if (method.getParameters().size() != 1) {
      registration.error(method, "@Subscribe methods must take exactly one parameter");
      return null;
    }

    final TypeMirror type = method.getParameters().getFirst().asType();
    if (type.getKind().isPrimitive()) {
      registration.error(method, "@Subscribe methods must take an object");
      return null;
    }

    if (!annotated(type)) {
      registration.error(method, "@Subscribe methods must take an @Event type");
      return null;
    }

    return type;
  }

  private static boolean annotated(final TypeMirror type) {
    return type instanceof final DeclaredType declared
        && declared.asElement().getAnnotation(Event.class) != null;
  }

  private static TypeMirror key(final BeanRegistration registration, final Map<TypeMirror, TypeMirror> keys, final TypeMirror type) {
    for (final TypeMirror existing : keys.keySet()) {
      if (registration.processing.types().isSameType(existing, type)) {
        return existing;
      }
    }

    keys.put(type, type);
    return type;
  }

  private static List<Expr> handlerExprs(final BeanRegistration registration, final TypeRef eventType, final List<ExecutableElement> handlers) {
    final List<Expr> exprs = new ArrayList<>(handlers.size());
    for (final ExecutableElement method : handlers) {
      final TypeElement owner = (TypeElement) method.getEnclosingElement();
      final String name = method.getParameters().getFirst().getSimpleName().toString();
      final Subscribe subscribe = method.getAnnotation(Subscribe.class);
      final int priority = subscribe == null ? 0 : subscribe.priority();

      final Expr lambda = Exprs.lambda(name, Exprs.invoke(
          registration.get(owner),
          method.getSimpleName().toString(),
          List.of(Exprs.name(name).cast(eventType))));

      if (priority == 0) {
        exprs.add(lambda);
      } else {
        exprs.add(Exprs.invokeStatic(EventHandler.class, "of", Expr.lit(priority), lambda));
      }
    }
    return exprs;
  }
}
