package io.iridium4j.test;

import org.junit.jupiter.api.extension.ExtendWith;

import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Starts an isolated {@link io.iridium4j.core.context.ApplicationContext} for a
 * JUnit 5 test class, runs all discovered
 * {@link io.iridium4j.core.context.ContextCustomizer} providers, and injects
 * managed beans into {@link InjectBean}-annotated fields and test method
 * parameters.
 *
 * <p>Module-specific test configuration is controlled by module-owned
 * annotations such as {@code @WebTest}, {@code @WebSocketTest},
 * {@code @EventTest}, and {@code @TestProperty}.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Inherited
@ExtendWith(ApplicationTestExtension.class)
public @interface ApplicationTest {

  /**
   * Inline configuration property overrides in {@code key=value} format.
   *
   * @return inline property overrides
   */
  String[] properties() default {};

  /**
   * Active configuration profiles ({@code iridium.profiles}).
   *
   * @return active profile names
   */
  String[] profiles() default {};

  /**
   * Controls whether the {@link io.iridium4j.core.context.ApplicationContext}
   * is shared across all test methods in the class or recreated per test
   * method.
   *
   * @return the context lifecycle scope (defaults to {@link TestLifecycle#PER_CLASS})
   */
  TestLifecycle lifecycle() default TestLifecycle.PER_CLASS;
}
