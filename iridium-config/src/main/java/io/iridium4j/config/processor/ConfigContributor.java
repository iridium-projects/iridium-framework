package io.iridium4j.config.processor;

import io.iridium4j.codegen.ServiceProvider;
import io.iridium4j.codegen.bean.BeanContributor;
import io.iridium4j.codegen.bean.BeanRegistration;
import io.iridium4j.codegen.code.Types;
import io.iridium4j.codegen.model.Elements;
import io.iridium4j.config.ConfigurationProperties;
import io.iridium4j.core.component.Component;

import javax.lang.model.element.ElementKind;
import javax.lang.model.element.TypeElement;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Registers {@code @ConfigurationProperties} types (direct, nested, and
 * composed via meta-annotations) as beans during annotation processing.
 */
@ServiceProvider
public final class ConfigContributor implements BeanContributor {

  /**
   * Adds a bean for each {@code @ConfigurationProperties} type.
   *
   * @param registration the bean registration context
   */
  @Override
  public void contribute(final BeanRegistration registration) {
    final Set<TypeElement> configs = new LinkedHashSet<>();
    configs.addAll(registration.types(ConfigurationProperties.class, ElementKind.CLASS));
    configs.addAll(registration.types(ConfigurationProperties.class, ElementKind.RECORD));
    configs.addAll(Elements.typesWithAnnotation(
      registration.processing,
      ConfigurationProperties.class,
      ElementKind.CLASS,
      ElementKind.RECORD
    ));

    for (final TypeElement config : configs) {
      if (config.getAnnotation(Component.class) != null || registration.isRegistered(config)) {
        registration.error(config, "@ConfigurationProperties cannot be combined with @Component");
        continue;
      }
      final String name = registration.beanName(config);
      if (!registration.claim(config, name)) {
        continue;
      }
      final var init = ConfigBinding.bindRoot(registration.processing, config, registration.pool());
      if (init != null) {
        registration.registerClaimed(config, name, Types.of(config), init, "config");
      }
    }
  }
}
