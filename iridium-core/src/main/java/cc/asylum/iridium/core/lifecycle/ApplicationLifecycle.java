package cc.asylum.iridium.core.lifecycle;

/**
 * Service-provider and bean interface for components that participate in the
 * application startup, shutdown, and hot-reload lifecycle.
 *
 * <p>Implementations may be registered in {@link cc.asylum.iridium.core.bean.BeanPool}
 * or discovered via {@link java.util.ServiceLoader}. When both exist for the
 * same concrete class, the bean pool instance takes precedence.
 *
 * <p>Participants are started and reloaded in ascending {@link #priority()}
 * order and stopped in reverse order.
 */
public interface ApplicationLifecycle {

  /**
   * Returns the lifecycle ordering priority. Lower values start and reload
   * earlier and stop later.
   *
   * @return the priority value (defaults to {@code 0})
   */
  default int priority() {
    return 0;
  }

  /**
   * Starts this lifecycle participant after bean pool initialization completes.
   */
  default void start() {
  }

  /**
   * Stops this lifecycle participant during shutdown or startup rollback.
   */
  default void stop() {
  }

  /**
   * Reloads this lifecycle participant after bean pool reinitialization.
   */
  default void reload() {
  }

  /**
   * Returns whether this participant requires the JVM entry point to stay alive
   * until shutdown is triggered.
   *
   * @return {@code true} to keep the application running until shutdown
   */
  default boolean keepAlive() {
    return false;
  }
}
