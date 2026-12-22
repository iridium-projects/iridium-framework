package cc.asylum.iridium.validation;

import cc.asylum.iridium.codegen.ServiceProvider;
import cc.asylum.iridium.core.annotation.Internal;
import cc.asylum.iridium.core.lifecycle.ApplicationLifecycle;

/**
 * Resets and reinitializes {@link Validation} during hot reload before
 * higher-priority services (such as web routes) rebind.
 */
@Internal
@ServiceProvider
public final class ValidationLifecycle implements ApplicationLifecycle {

  /**
   * Priority ensuring validation metadata reloads before default-priority
   * services.
   */
  public static final int PRIORITY = -100;

  @Override
  public int priority() {
    return PRIORITY;
  }

  @Override
  public void start() {
    Validation.initialize();
  }

  @Override
  public void reload() {
    Validation.reload();
  }
}
