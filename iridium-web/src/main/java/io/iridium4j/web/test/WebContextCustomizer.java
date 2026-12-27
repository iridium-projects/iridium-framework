package io.iridium4j.web.test;

import io.iridium4j.codegen.ServiceProvider;
import io.iridium4j.core.annotation.Internal;
import io.iridium4j.core.context.ApplicationContext;
import io.iridium4j.core.context.ContextCustomizer;
import io.iridium4j.web.config.WebServerConfig;
import io.iridium4j.web.router.Router;
import io.iridium4j.web.view.Views;
import io.iridium4j.web.webserver.WebServer;
import io.iridium4j.web.webserver.WebServerLifecycle;

import java.lang.reflect.Method;

/**
 * {@link ContextCustomizer} that configures {@link WebServerLifecycle},
 * {@link Router}, and {@link HttpTestClient} according to {@link WebTest}.
 */
@Internal
@ServiceProvider
public final class WebContextCustomizer implements ContextCustomizer {

  @Override
  public void customize(
      final Class<?> testClass,
      final Method testMethod,
      final ApplicationContext.Builder builder
  ) {
    final WebTest annotation = resolveAnnotation(testClass, testMethod);
    final WebEnvironment mode = annotation != null ? annotation.value() : WebEnvironment.RANDOM_PORT;

    switch (mode) {
      case NONE -> builder.lifecycleFilter(lifecycle -> !(lifecycle instanceof WebServerLifecycle));
      case MOCK -> {
        builder.lifecycleFilter(lifecycle -> !(lifecycle instanceof WebServerLifecycle));
        builder.customizeBeans(pool -> {
          pool.onReady(() -> Router.load(pool));
          pool.register("httpTestClient", HttpTestClient.class, () -> HttpTestClient.mock(
              pool.find(Router.class).orElseGet(() -> Router.load(pool)),
              pool.find(Views.class).orElse(null)
          ));
        });
      }
      case RANDOM_PORT -> {
        builder.defaultProperty("iridium.server.host", "127.0.0.1");
        builder.defaultProperty("iridium.server.port", "0");
        builder.customizeBeans(pool -> {
          if (WebServer.isPresent(pool)) {
            pool.register(
                "httpTestClient",
                HttpTestClient.class,
                () -> HttpTestClient.live(pool.get(WebServerConfig.class))
            );
          } else if (annotation != null) {
            throw new IllegalStateException(
                "@WebTest(RANDOM_PORT) requires a WebServer implementation on the classpath (e.g. iridium-web-undertow)"
            );
          } else if (pool.findDefinition(Router.class).isPresent()) {
            pool.onReady(() -> Router.load(pool));
            pool.register("httpTestClient", HttpTestClient.class, () -> HttpTestClient.mock(
                pool.get(Router.class),
                pool.find(Views.class).orElse(null)
            ));
          }
        });
      }
    }
  }

  private static WebTest resolveAnnotation(final Class<?> testClass, final Method testMethod) {
    if (testMethod != null) {
      final WebTest onMethod = testMethod.getAnnotation(WebTest.class);
      if (onMethod != null) {
        return onMethod;
      }
    }
    if (testClass != null) {
      for (Class<?> current = testClass; current != null && current != Object.class; current = current.getSuperclass()) {
        final WebTest onClass = current.getDeclaredAnnotation(WebTest.class);
        if (onClass != null) {
          return onClass;
        }
      }
    }
    return null;
  }
}
