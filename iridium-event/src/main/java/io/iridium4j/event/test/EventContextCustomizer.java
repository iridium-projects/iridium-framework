package io.iridium4j.event.test;

import io.iridium4j.codegen.ServiceProvider;
import io.iridium4j.core.annotation.Internal;
import io.iridium4j.core.context.ApplicationContext;
import io.iridium4j.core.context.ContextCustomizer;
import io.iridium4j.event.EventBus;

import java.lang.reflect.Method;

/**
 * {@link ContextCustomizer} that registers an {@link EventRecorder} bean
 * attached to the context's {@link EventBus} and configures synchronous event
 * dispatch when {@link EventTest} requests it.
 */
@Internal
@ServiceProvider
public final class EventContextCustomizer implements ContextCustomizer {

  @Override
  public void customize(
      final Class<?> testClass,
      final Method testMethod,
      final ApplicationContext.Builder builder
  ) {
    final EventTest eventTest = resolveAnnotation(testClass, testMethod);
    final boolean sync = eventTest != null && eventTest.sync();

    builder.customizeBeans(pool -> {
      if (pool.findDefinition(EventBus.class).isEmpty()) {
        return;
      }

      final EventRecorder recorder = new EventRecorder();
      pool.put("eventRecorder", recorder);
      pool.onReady(() -> pool.find(EventBus.class).ifPresent(bus -> {
        if (sync) {
          bus.syncMode(true);
        }
        recorder.attach(bus);
      }));
    });
  }

  private static EventTest resolveAnnotation(final Class<?> testClass, final Method testMethod) {
    if (testMethod != null) {
      final EventTest onMethod = testMethod.getAnnotation(EventTest.class);
      if (onMethod != null) {
        return onMethod;
      }
    }
    if (testClass != null) {
      for (Class<?> current = testClass; current != null && current != Object.class; current = current.getSuperclass()) {
        final EventTest onClass = current.getDeclaredAnnotation(EventTest.class);
        if (onClass != null) {
          return onClass;
        }
      }
    }
    return null;
  }
}
