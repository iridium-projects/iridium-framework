package io.iridium4j.config.test;

import io.iridium4j.config.Config;
import io.iridium4j.config.Environment;

import java.util.Map;
import java.util.Objects;

/**
 * Configuration helper for unit tests.
 *
 * <p>Prefer {@link #environment(Map)} for pure in-memory {@link Environment}
 * tests without touching static state, or use {@link #open(Map)} /
 * {@link #with(Map, ThrowingRunnable)} when exercising code that reads the
 * process-wide {@link Config} facade directly.
 */
public final class TestConfig implements AutoCloseable {

  /**
   * Functional interface allowing checked exceptions inside
   * {@link #with(Map, ThrowingRunnable)}.
   */
  @FunctionalInterface
  public interface ThrowingRunnable {

    /**
     * Executes the scoped action.
     *
     * @throws Exception if the action fails
     */
    void run() throws Exception;
  }

  private final Config.Snapshot previous;
  private boolean closed;

  private TestConfig(final Config.Snapshot previous) {
    this.previous = previous;
  }

  /**
   * Creates a pure in-memory {@link Environment} backed solely by
   * {@code values} without modifying static {@link Config} state.
   *
   * @param values configuration key/value pairs
   * @return an isolated in-memory environment
   */
  public static Environment environment(final Map<String, String> values) {
    Objects.requireNonNull(values, "values must not be null");
    return Environment.of(values);
  }

  /**
   * Opens a scoped override on the static {@link Config} facade and restores
   * the previous state on {@link #close()}.
   *
   * @param overrides configuration key/value overrides
   * @return an {@link AutoCloseable} scope guard
   */
  public static TestConfig open(final Map<String, String> overrides) {
    Objects.requireNonNull(overrides, "overrides must not be null");
    final Config.Snapshot snapshot = Config.snapshot();
    Config.reset();
    Config.override(overrides);
    return new TestConfig(snapshot);
  }

  /**
   * Executes {@code action} with {@code overrides} active on the static
   * {@link Config} facade and restores the previous configuration afterward.
   *
   * @param overrides configuration key/value overrides
   * @param action    code to execute
   */
  public static void with(final Map<String, String> overrides, final ThrowingRunnable action) {
    Objects.requireNonNull(overrides, "overrides must not be null");
    Objects.requireNonNull(action, "action must not be null");
    try (final TestConfig ignored = open(overrides)) {
      action.run();
    } catch (final RuntimeException | Error failure) {
      throw failure;
    } catch (final Exception failure) {
      throw new IllegalStateException("TestConfig scoped action failed", failure);
    }
  }

  @Override
  public void close() {
    if (!this.closed) {
      this.closed = true;
      Config.restore(this.previous);
    }
  }
}
