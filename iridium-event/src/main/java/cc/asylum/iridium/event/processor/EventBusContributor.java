package cc.asylum.iridium.event.processor;

import cc.asylum.iridium.codegen.ServiceProvider;
import cc.asylum.iridium.codegen.bean.BeanContributor;
import cc.asylum.iridium.codegen.bean.BeanRegistration;
import cc.asylum.iridium.codegen.code.Exprs;
import cc.asylum.iridium.codegen.code.Types;
import cc.asylum.iridium.codegen.model.Elements;
import cc.asylum.iridium.core.annotation.Internal;
import cc.asylum.iridium.event.EventBus;
import cc.asylum.iridium.event.Subscribe;

import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;

/**
 * Registers an {@link EventBus} bean when at least one {@code @Subscribe}
 * method is present.
 */
@Internal
@ServiceProvider
public final class EventBusContributor implements BeanContributor {

  /**
   * Adds the event bus bean when subscribers are found.
   *
   * @param registration the bean registration context
   */
  @Override
  public void contribute(final BeanRegistration registration) {
    if (registration.methods(Subscribe.class).isEmpty() || registration.claimed("eventBus")) {
      return;
    }

    registration.register(
        null,
        "eventBus",
        EventBus.class,
        Exprs.new_(Types.of(EventBus.class), registration.args(constructor(registration))));
  }

  private static ExecutableElement constructor(final BeanRegistration registration) {
    final TypeElement type = registration.processing.elements().getTypeElement(EventBus.class.getName());
    if (type == null) {
      return null;
    }

    return Elements.constructor(type);
  }
}
