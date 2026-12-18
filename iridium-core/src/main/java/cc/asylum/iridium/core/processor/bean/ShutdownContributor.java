package cc.asylum.iridium.core.processor.bean;

import cc.asylum.forgery.expr.Expr;
import cc.asylum.iridium.codegen.Service;
import cc.asylum.iridium.codegen.bean.BeanContributor;
import cc.asylum.iridium.codegen.bean.BeanRegistration;
import cc.asylum.iridium.codegen.code.Exprs;
import cc.asylum.iridium.core.hook.OnShutdown;
import cc.asylum.iridium.core.hook.ShutdownHook;

import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import java.util.List;

/**
 * Registers {@link ShutdownHook} beans for {@link OnShutdown} methods.
 *
 * <p>Each annotated method must belong to a {@code @Register} type with a
 * registered bean.
 */
@Service
public final class ShutdownContributor implements BeanContributor {

  /**
   * Contributes shutdown hook registrations for every {@link OnShutdown} method.
   *
   * @param registration the registration being built
   */
  @Override
  public void contribute(final BeanRegistration registration) {
    for (final ExecutableElement method : registration.methods(OnShutdown.class)) {
      final TypeElement enclosing = registration.requireOwner(method, "OnShutdown");
      if (enclosing == null) {
        continue;
      }

      final OnShutdown annotation = method.getAnnotation(OnShutdown.class);
      if (annotation == null) {
        throw new IllegalStateException("Could not find @OnShutdown annotation on " + method);
      }

      final String methodName = method.getSimpleName().toString();
      final Expr action = Expr.lambda(List.of(), registration.get(enclosing).invoke(methodName));
      final Expr hook = Exprs.invokeStatic(ShutdownHook.class, "of", Expr.lit(annotation.priority()), action);
      registration.register(method, enclosing.getQualifiedName() + "." + methodName, ShutdownHook.class, hook);
    }
  }
}
