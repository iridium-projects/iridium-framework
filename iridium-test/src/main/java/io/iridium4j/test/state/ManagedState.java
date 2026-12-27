package io.iridium4j.test.state;

import io.iridium4j.core.annotation.Internal;
import io.iridium4j.core.context.ApplicationContext;
import io.iridium4j.core.context.TestResettable;
import org.mockito.Mockito;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;

/**
 * Holds the managed {@link ApplicationContext} and Mockito test doubles
 * created for a test class or test method lifecycle.
 *
 * @param context      the active application context for the test
 * @param mockFields   test fields mapped to their injected Mockito mock instances
 * @param spyFields    test fields mapped to their injected Mockito spy instances
 * @param mocksToReset Mockito mocks and spies to reset between test invocations
 */
@Internal
public record ManagedState(
  ApplicationContext context,
  Map<Field, Object> mockFields,
  Map<Field, Object> spyFields,
  List<Object> mocksToReset
) implements AutoCloseable {

  /**
   * Resets all {@link TestResettable} beans in the context and all tracked
   * Mockito mocks before the next test runs.
   */
  public void resetForNextTest() {
    for (final TestResettable resettable : this.context.all(TestResettable.class)) {
      resettable.resetForNextTest();
    }

    if (!this.mocksToReset.isEmpty()) {
      Mockito.reset(this.mocksToReset.toArray());
    }
  }

  @Override
  public void close() {
    this.context.close();
  }
}
