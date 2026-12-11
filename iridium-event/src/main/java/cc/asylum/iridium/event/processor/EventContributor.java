package cc.asylum.iridium.event.processor;

import cc.asylum.forgery.expr.Expr;
import cc.asylum.forgery.model.TypeRef;
import cc.asylum.iridium.codegen.Register;
import cc.asylum.iridium.codegen.Service;
import cc.asylum.iridium.codegen.bean.BeanContributor;
import cc.asylum.iridium.codegen.bean.BeanRegistration;
import cc.asylum.iridium.codegen.code.Exprs;
import cc.asylum.iridium.codegen.code.Types;
import cc.asylum.iridium.codegen.model.Mirrors;
import cc.asylum.iridium.codegen.model.TypeMirrors;
import cc.asylum.iridium.core.annotation.Internal;
import cc.asylum.iridium.core.bean.BeanPool;
import cc.asylum.iridium.event.Event;
import cc.asylum.iridium.event.EventBus;
import cc.asylum.iridium.event.EventDefinition;
import cc.asylum.iridium.event.EventHandler;
import cc.asylum.iridium.event.Subscribe;

import javax.lang.model.element.Element;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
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
@Service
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
      final String nested = nestedName(registration, type);
      final TypeRef eventType = Types.of(type);
      final TypeRef handlerArray = TypeRef.parameterized(EventHandler.class, eventType).array();
      final Expr[] handlerExprs = handlerExprs(registration, eventType, handlers);
      final int assigned = id++;

      registration.nest(types -> types.nest(nested, definition -> {
        definition.implements_(Types.parameterized(EventDefinition.class, eventType));
        definition.field(Types.parameterized(EventHandler.class, eventType).array(), "handlers", field -> field.private_().final_());
        definition.constructor(constructor -> {
          constructor.parameter(BeanPool.class, "pool");
          constructor.body(body -> {
            body.assign(
                Expr.this_().field("handlers"),
                Expr.newArray(Types.of(EventHandler.class), handlerExprs)
                    .cast(handlerArray));
          });
        });

        definition.method("id", method -> {
          method.public_().overrides().returns(int.class);
          method.body(body -> body.return_(Expr.lit(assigned)));
        });

        definition.method("type", method -> {
          method.public_().overrides().returns(Types.parameterized(Class.class, eventType));
          method.body(body -> body.return_(Exprs.classLit(eventType)));
        });

        definition.method("handlers", method -> {
          method.public_().overrides().returns(Types.parameterized(EventHandler.class, eventType).array());
          method.body(body -> body.return_(Expr.this_().field("handlers")));
        });

      }));

      registration.registrar.line(
          registration.pool().invoke("get", Exprs.classLit(EventBus.class))
              .invoke("register", Expr.new_(TypeRef.of(nested), registration.pool())));
    }
  }

  private static TypeMirror eventType(final BeanRegistration registration, final ExecutableElement method) {
    final Element enclosing = method.getEnclosingElement();
    if (!(enclosing instanceof final TypeElement owner) || Mirrors.meta(owner, Register.class) == null) {
      registration.error(method, "@Subscribe methods must be declared on a @Register type");
      return null;
    }

    if (!registration.claimed(registration.beanName(owner))) {
      registration.error(owner, "no bean registered for '" + registration.beanName(owner) + "'");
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
    return type instanceof javax.lang.model.type.DeclaredType declared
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

  private static Expr[] handlerExprs(final BeanRegistration registration, final TypeRef eventType, final List<ExecutableElement> handlers) {
    final Expr[] exprs = new Expr[handlers.size()];
    for (int i = 0; i < handlers.size(); i++) {
      final ExecutableElement method = handlers.get(i);
      final TypeElement owner = (TypeElement) method.getEnclosingElement();
      final String name = method.getParameters().getFirst().getSimpleName().toString();

      exprs[i] = Exprs.lambda(name, Exprs.invoke(
          registration.pool().invoke("get", Exprs.classLit(owner)),
          method.getSimpleName().toString(),
          List.of(Exprs.name(name).cast(eventType))));
    }
    return exprs;
  }

  private static String nestedName(final BeanRegistration registration, final TypeMirror type) {
    final String qualified = TypeMirrors.qualified(registration.processing.types(), type);
    final int dot = qualified.lastIndexOf('.');
    final String simple = dot < 0 ? qualified : qualified.substring(dot + 1);
    return simple.replace('.', '_') + "Definition";
  }
}
