package io.iridium4j.event.processor;

import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.ServiceProvider;
import io.iridium4j.codegen.bean.BeanContributor;
import io.iridium4j.codegen.bean.BeanRegistration;
import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.codegen.code.Types;
import io.iridium4j.codegen.model.Elements;
import io.iridium4j.codegen.model.MergedAnnotations;
import io.iridium4j.core.annotation.Internal;
import io.iridium4j.event.Event;
import io.iridium4j.event.EventBus;
import io.iridium4j.event.EventDefinition;
import io.iridium4j.event.EventHandler;
import io.iridium4j.event.Subscribe;
import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.forgery.model.TypeRef;

import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Generates event definitions and handler wiring for {@code @Subscribe}
 * methods (directly or via composed meta-annotations) during annotation
 * processing.
 */
@Internal
@ServiceProvider
public final class EventContributor implements BeanContributor {

  /**
   * Discovers all {@link Subscribe} methods in the current round, including
   * methods carrying composed meta-annotations.
   *
   * @param registration the bean registration context
   * @return matching methods in encounter order
   */
  static Set<ExecutableElement> subscribeMethods(final BeanRegistration registration) {
    final Set<ExecutableElement> methods = new LinkedHashSet<>(registration.methods(Subscribe.class));
    for (final TypeElement type : Elements.allTypes(registration.processing.round(), ElementKind.CLASS, ElementKind.RECORD)) {
      final List<? extends Element> enclosed = type.getEnclosedElements();
      if (enclosed == null) {
        continue;
      }
      for (final Element member : enclosed) {
        if (member.getKind() == ElementKind.METHOD
          && member instanceof final ExecutableElement method
          && MergedAnnotations.from(registration.processing, method).isPresent(Subscribe.class)) {
          methods.add(method);
        }
      }
    }
    return methods;
  }

  /**
   * Generates and registers a definition for each subscribed event type.
   *
   * @param registration the bean registration context
   */
  @Override
  public void contribute(final BeanRegistration registration) {
    final Map<TypeMirror, List<ExecutableElement>> byType = new HashMap<>();
    final Map<TypeMirror, TypeMirror> keys = new IdentityHashMap<>();
    for (final ExecutableElement method : subscribeMethods(registration)) {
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

    if (!annotated(registration.processing, type)) {
      registration.error(method, "@Subscribe methods must take an @Event type");
      return null;
    }

    return type;
  }

  private static boolean annotated(final Processing processing, final TypeMirror type) {
    if (!(type instanceof final DeclaredType declared) || declared.asElement() == null) {
      return false;
    }
    return declared.asElement().getAnnotation(Event.class) != null
      || MergedAnnotations.from(processing, declared.asElement()).isPresent(Event.class);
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
      final int priority = MergedAnnotations.from(registration.processing, method)
        .get(Subscribe.class)
        .map(ann -> ann.integer("priority", 0))
        .orElseGet(() -> {
          final Subscribe subscribe = method.getAnnotation(Subscribe.class);
          return subscribe == null ? 0 : subscribe.priority();
        });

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
