package io.iridium4j.core.context;

/**
 * Optional lifecycle contract for test-support beans (such as event recorders)
 * whose recorded state should be cleared between test methods when an
 * {@link ApplicationContext} is shared across a test class.
 */
public interface TestResettable {

  /**
   * Resets mutable test state before or after an individual test method runs.
   */
  void resetForNextTest();
}
