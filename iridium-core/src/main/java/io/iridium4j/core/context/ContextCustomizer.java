package io.iridium4j.core.context;

import java.lang.reflect.Method;

/**
 * Service-provider SPI implemented by framework modules to configure an
 * {@link ApplicationContext.Builder} from annotations present on a test class
 * or test method.
 *
 * <p>Implementations are discovered via {@link java.util.ServiceLoader}, keeping
 * module-specific test annotations and behavior inside their owning modules
 * rather than in {@code iridium-test}.
 */
public interface ContextCustomizer {

  /**
   * Customizes {@code builder} before the {@link ApplicationContext} starts.
   *
   * @param testClass  the test class being executed
   * @param testMethod the current test method, or {@code null} when building a
   *                   class-scoped context
   * @param builder    the context builder to customize
   */
  void customize(
      final Class<?> testClass,
      final Method testMethod,
      final ApplicationContext.Builder builder
  );
}
