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
   * @return the priority; defaults to {@code 0}, with higher values running first
   */
  default int priority() {
    return 0;
  }
}
