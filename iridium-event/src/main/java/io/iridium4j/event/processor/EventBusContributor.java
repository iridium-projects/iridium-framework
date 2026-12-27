package io.iridium4j.event.processor;

import io.iridium4j.codegen.ServiceProvider;
import io.iridium4j.codegen.bean.BeanContributor;
import io.iridium4j.codegen.bean.BeanRegistration;
import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.codegen.code.Types;
import io.iridium4j.codegen.model.Elements;
import io.iridium4j.core.annotation.Internal;
import io.iridium4j.core.component.Inject;
import io.iridium4j.event.EventBus;
import io.iridium4j.event.Subscribe;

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
   * Adds the event bus bean as a synthetic registration when subscribers are
   * found so multiple modules can safely share the single {@code eventBus} bean.
   *
   * @param registration the bean registration context
   */
  @Override
  public void contribute(final BeanRegistration registration) {
    if (registration.methods(Subscribe.class).isEmpty() || registration.claimed("eventBus")) {
      return;
    }

    final ExecutableElement target = this.constructor(registration);
    registration.registerSynthetic(
      null,
      "eventBus",
      EventBus.class,
      Exprs.new_(Types.of(EventBus.class), registration.args(target))
    );
  }

  private ExecutableElement constructor(final BeanRegistration registration) {
    final TypeElement type = registration.processing.elements().getTypeElement(EventBus.class.getName());
    if (type == null) {
      return null;
    }

    for (final ExecutableElement candidate : Elements.constructors(type)) {
      if (candidate.getAnnotation(Inject.class) != null) {
        return candidate;
      }
    }

    return Elements.constructor(type);
  }
}
