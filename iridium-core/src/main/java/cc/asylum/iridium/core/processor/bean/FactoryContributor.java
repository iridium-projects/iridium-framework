package cc.asylum.iridium.core.processor.bean;

import cc.asylum.iridium.codegen.ServiceProvider;
import cc.asylum.iridium.codegen.bean.BeanContributor;
import cc.asylum.iridium.codegen.bean.BeanRegistration;
import cc.asylum.iridium.codegen.code.Exprs;
import cc.asylum.iridium.codegen.code.Types;
import cc.asylum.iridium.core.bean.Bean;

import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;

/**
 * Registers beans produced by {@link Bean} factory methods.
 *
 * <p>Each factory method must be declared on a {@code @Register} type. The
 * generated bean is obtained by invoking the method on the enclosing bean.
 */
@ServiceProvider
public final class FactoryContributor implements BeanContributor {

  /**
   * Contributes registrations for every {@link Bean} method in the round.
   *
   * @param registration the registration being built
   */
  @Override
  public void contribute(final BeanRegistration registration) {
    for (final ExecutableElement method : registration.methods(Bean.class)) {
      final TypeElement enclosing = (TypeElement) method.getEnclosingElement();
      if (!registration.isRegistered(enclosing)) {
        registration.error(method, "@Bean methods must be declared on a @Register type");
        continue;
      }

      final String name = method.getSimpleName().toString();
      registration.register(
          method,
          name,
          Types.raw(method.getReturnType()),
          Exprs.invoke(registration.get(enclosing), name, registration.args(method)));
    }
  }
}
