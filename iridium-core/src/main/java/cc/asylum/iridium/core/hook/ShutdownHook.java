package cc.asylum.iridium.core.hook;

/**
 * A task executed during application shutdown.
 *
 * <p>Hooks are ordered by {@link #priority()}; higher priorities run first.
 */
@FunctionalInterface
public interface ShutdownHook {

  /**
   * Runs the shutdown task.
   */
  void run();

  /**
   * Returns the ordering priority of this hook.
   *
   * @return the priority; defaults to {@code 0}, with lower values running first
   */
  default int priority() {
    return 0;
  }

  /**
   * Creates a shutdown hook with the given priority and action.
   *
   * @param priority the ordering priority
   * @param action the task to run on shutdown
   * @return a new shutdown hook
   */
  static ShutdownHook of(final int priority, final Runnable action) {
    return new ShutdownHook() {
      @Override
      public void run() {
        action.run();
      }

      @Override
      public int priority() {
        return priority;
      }
    };
  }
}
