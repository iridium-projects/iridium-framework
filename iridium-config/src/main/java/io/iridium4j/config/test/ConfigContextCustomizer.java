package io.iridium4j.config.test;

import io.iridium4j.codegen.ServiceProvider;
import io.iridium4j.core.annotation.Internal;
import io.iridium4j.core.context.ApplicationContext;
import io.iridium4j.core.context.ContextCustomizer;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * {@link ContextCustomizer} that applies {@link TestProperty} annotations from
 * the test class hierarchy and optional test method to the
 * {@link ApplicationContext.Builder}.
 */
@Internal
@ServiceProvider
public final class ConfigContextCustomizer implements ContextCustomizer {

  @Override
  public void customize(
      final Class<?> testClass,
      final Method testMethod,
      final ApplicationContext.Builder builder
  ) {
    if (testClass != null) {
      final List<Class<?>> hierarchy = new ArrayList<>();
      for (Class<?> current = testClass; current != null && current != Object.class; current = current.getSuperclass()) {
        hierarchy.add(current);
      }
      for (int i = hierarchy.size() - 1; i >= 0; i--) {
        for (final TestProperty property : hierarchy.get(i).getDeclaredAnnotationsByType(TestProperty.class)) {
          builder.property(property.key(), property.value());
        }
      }
    }

    if (testMethod != null) {
      for (final TestProperty property : testMethod.getAnnotationsByType(TestProperty.class)) {
        builder.property(property.key(), property.value());
      }
    }
  }
}
