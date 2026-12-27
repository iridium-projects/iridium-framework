package io.iridium4j.ws.test;

import io.iridium4j.codegen.ServiceProvider;
import io.iridium4j.config.WebSocketConfig;
import io.iridium4j.core.annotation.Internal;
import io.iridium4j.core.context.ApplicationContext;
import io.iridium4j.core.context.ContextCustomizer;
import io.iridium4j.ws.WebSocketRouter;
import io.iridium4j.ws.server.WebSocketServer;
import io.iridium4j.ws.server.WebSocketServerLifecycle;

import java.lang.reflect.Method;

/**
 * {@link ContextCustomizer} that configures {@link WebSocketServerLifecycle},
 * {@link WebSocketRouter}, and {@link WebSocketTestClient} according to
 * {@link WebSocketTest}.
 */
@Internal
@ServiceProvider
public final class WebSocketContextCustomizer implements ContextCustomizer {

  @Override
  public void customize(
      final Class<?> testClass,
      final Method testMethod,
      final ApplicationContext.Builder builder
  ) {
    final WebSocketTest annotation = resolveAnnotation(testClass, testMethod);
    final WebSocketEnvironment mode = annotation != null ? annotation.value() : WebSocketEnvironment.RANDOM_PORT;

    switch (mode) {
      case NONE -> builder.lifecycleFilter(lifecycle -> !(lifecycle instanceof WebSocketServerLifecycle));
      case RANDOM_PORT -> {
        builder.defaultProperty("iridium.ws.host", "127.0.0.1");
        builder.defaultProperty("iridium.ws.port", "0");
        builder.customizeBeans(pool -> {
          pool.onReady(() -> WebSocketRouter.load(pool));
          if (WebSocketServer.isPresent(pool)) {
            pool.register(
                "webSocketTestClient",
                WebSocketTestClient.class,
                () -> new WebSocketTestClient(pool.get(WebSocketConfig.class))
            );
          } else if (annotation != null) {
            throw new IllegalStateException(
                "@WebSocketTest(RANDOM_PORT) requires a WebSocketServer implementation on the classpath (e.g. iridium-websocket-netty)"
            );
          }
        });
      }
    }
  }

  private static WebSocketTest resolveAnnotation(final Class<?> testClass, final Method testMethod) {
    if (testMethod != null) {
      final WebSocketTest onMethod = testMethod.getAnnotation(WebSocketTest.class);
      if (onMethod != null) {
        return onMethod;
      }
    }
    if (testClass != null) {
      for (Class<?> current = testClass; current != null && current != Object.class; current = current.getSuperclass()) {
        final WebSocketTest onClass = current.getDeclaredAnnotation(WebSocketTest.class);
        if (onClass != null) {
          return onClass;
        }
      }
    }
    return null;
  }
}
