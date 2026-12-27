package io.iridium4j.test;

/**
 * Controls the lifetime of the
 * {@link io.iridium4j.core.context.ApplicationContext} started by
 * {@link ApplicationTest}.
 */
public enum TestLifecycle {

  /**
   * Starts a single {@link io.iridium4j.core.context.ApplicationContext} once
   * per test class, resets {@link io.iridium4j.core.context.TestResettable}
   * beans and Mockito mocks/spies after each test method, and closes the
   * context after all tests finish.
   */
  PER_CLASS,

  /**
   * Starts a fresh {@link io.iridium4j.core.context.ApplicationContext} before
   * each test method and closes it immediately after.
   */
  PER_METHOD
}
