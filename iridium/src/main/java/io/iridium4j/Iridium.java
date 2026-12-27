package io.iridium4j;

import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.config.ConfigInitializer;
import io.iridium4j.core.context.ApplicationContext;
import io.iridium4j.core.lifecycle.ApplicationLifecycle;
import io.iridium4j.core.lifecycle.FatalErrorHandler;
import io.iridium4j.core.util.ServiceUtils;
import io.iridium4j.event.EventBus;
import io.iridium4j.log.LogLevels;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.function.Consumer;

/**
 * Application bootstrap that prepares configuration, initializes the bean pool,
 * starts discovered {@link ApplicationLifecycle} participants, manages shutdown
 * orchestration, and blocks while any participant requests keep-alive.
 */
@Slf4j
public final class Iridium implements AutoCloseable, FatalErrorHandler {

  private final String[] args;
  private final boolean banner;
  private final boolean shutdownHookEnabled;
  private final Consumer<BeanPool> beanCustomizer;
  private final boolean clearBeansOnStop;
  private final CountDownLatch shutdownLatch = new CountDownLatch(1);
  private final Object lifecycleLock = new Object();
  private final List<ApplicationLifecycle> activeLifecycles = new ArrayList<>();
  private boolean stopping = false;
  private boolean stepStarting = false;
  private boolean rollingBack = false;
  private boolean stopClaimed = false;
  private boolean stopCompleted = false;
  private Thread startupThread;
  private Thread stopThread;
  private volatile List<ApplicationLifecycle> started = List.of();
  private volatile Thread shutdownHook;

  /**
   * Creates an application bootstrap with the given command-line arguments.
   *
   * @param args command-line arguments passed to discovered
   *             {@link ConfigInitializer} providers
   */
  public Iridium(final String... args) {
    this(args, true, true, null, false);
  }

  private Iridium(
    final String[] args,
    final boolean banner,
    final boolean shutdownHookEnabled,
    final Consumer<BeanPool> beanCustomizer,
    final boolean clearBeansOnStop
  ) {
    this.args = args == null ? new String[0] : args.clone();
    this.banner = banner;
    this.shutdownHookEnabled = shutdownHookEnabled;
    this.beanCustomizer = beanCustomizer;
    this.clearBeansOnStop = clearBeansOnStop;
  }

  /**
   * Returns a fluent builder for configuring an {@link Iridium} bootstrap
   * instance.
   *
   * @return a new bootstrap builder
   */
  public static Builder builder() {
    return new Builder();
  }

  /**
   * Starts the application and blocks until shutdown when any started
   * {@link ApplicationLifecycle} participant requests keep-alive.
   */
  public void run() {
    this.start();

    if (this.hasKeepAlive()) {
      this.awaitShutdown();
    }
  }

  /**
   * Prepares configuration, prints the banner, initializes the bean pool,
   * registers this instance in {@link BeanPool}, installs the JVM shutdown hook
   * (when enabled), and starts discovered {@link ApplicationLifecycle}
   * participants in ascending priority order.
   */
  public void start() {
    this.prepareConfig();
    if (this.banner) {
      Banner.print();
    }
    this.initializeBeans();

    final List<ApplicationLifecycle> lifecycles = this.discoverLifecycles();
    if (this.shutdownHookEnabled) {
      this.registerShutdownHook();
    }

    this.startLifecycles(lifecycles);
  }

  /**
   * Blocks the calling thread until shutdown completes or the thread is
   * interrupted.
   */
  public void awaitShutdown() {
    try {
      this.shutdownLatch.await();
    } catch (final InterruptedException interrupted) {
      Thread.currentThread().interrupt();
    }
  }

  /**
   * Reinitializes the bean pool, re-registers this instance, notifies active
   * (or discovered) {@link ApplicationLifecycle} participants in ascending
   * priority order, and stops any replaced {@link EventBus}. Restores the
   * previous bean pool state if reloading fails.
   */
  public void reload() {
    final BeanPool pool = BeanPool.instance();
    final BeanPool.Snapshot previous = pool.snapshot();
    final EventBus previousBus = pool.find(EventBus.class).orElse(null);
    try {
      this.initializeBeans();

      final ApplicationContext context = ApplicationContext.wrap(BeanPool.instance());
      final List<ApplicationLifecycle> targets = this.started.isEmpty()
        ? this.discoverLifecycles()
        : this.started;

      targets.forEach(lifecycle -> lifecycle.reload(context));

      final EventBus currentBus = BeanPool.instance().find(EventBus.class).orElse(null);
      if (previousBus != null && previousBus != currentBus) {
        previousBus.stop();
      }
    } catch (final Throwable failure) {
      BeanPool.instance().restore(previous);
      this.<RuntimeException>rethrow(failure);
    }
  }

  /**
   * Unregisters the JVM shutdown hook (if registered) and stops all started
   * {@link ApplicationLifecycle} participants in reverse priority order.
   */
  public void stop() {
    this.removeShutdownHook();
    this.stopInternal();
  }

  @Override
  public void close() {
    this.stop();
  }

  @Override
  public void onFatalError(final Throwable error) {
    log.error("Fatal error detected; initiating application shutdown", error);
    try {
      this.removeShutdownHook();
      this.stopInternal();
    } catch (final Throwable stopFailure) {
      log.error("Failed to complete shutdown after fatal error", stopFailure);
    } finally {
      this.shutdownLatch.countDown();
    }
  }

  /**
   * Discovers {@link ApplicationLifecycle} participants from {@link BeanPool}
   * and {@link ServiceLoader}, deduplicating by concrete class and sorting in
   * ascending priority order.
   *
   * @return discovered lifecycle participants sorted by priority
   */
  public List<ApplicationLifecycle> discoverLifecycles() {
    final List<ApplicationLifecycle> lifecycles = new ArrayList<>();
    final Set<Class<?>> beanTypes = new HashSet<>();

    for (final ApplicationLifecycle lifecycle : BeanPool.instance().all(ApplicationLifecycle.class)) {
      lifecycles.add(lifecycle);
      beanTypes.add(lifecycle.getClass());
    }

    ServiceUtils.loadAll(ApplicationLifecycle.class).stream()
      .filter(lifecycle -> !beanTypes.contains(lifecycle.getClass()))
      .forEach(lifecycles::add);

    lifecycles.sort(Comparator.comparingInt(ApplicationLifecycle::priority));
    return lifecycles;
  }

  void stopFromHook() {
    synchronized (this.lifecycleLock) {
      this.shutdownHook = null;
    }

    try {
      this.stopInternal();
    } finally {
      LogLevels.shutdown();
    }
  }

  private void prepareConfig() {
    for (final ConfigInitializer initializer : ServiceLoader.load(ConfigInitializer.class)) {
      initializer.prepare(this.args);
    }
  }

  private void initializeBeans() {
    if (this.beanCustomizer != null) {
      BeanPool.initialize(this.beanCustomizer);
    } else {
      BeanPool.initialize();
    }
    BeanPool.instance().putBuiltIn("iridium", this);
  }

  private void startLifecycles(final List<ApplicationLifecycle> lifecycles) {
    final ApplicationContext context = ApplicationContext.wrap(BeanPool.instance());

    synchronized (this.lifecycleLock) {
      if (this.stopping) {
        return;
      }
      this.startupThread = Thread.currentThread();
    }

    try {
      for (final ApplicationLifecycle lifecycle : lifecycles) {
        if (!this.beginStartupStep()) {
          return;
        }

        final Throwable failure = this.invokeStart(lifecycle, context);
        if (failure != null) {
          this.rollbackStartupFailure(lifecycle, context, failure);
          this.<RuntimeException>rethrow(failure);
        }

        if (!this.completeStartupStep(lifecycle, context)) {
          return;
        }
      }
    } finally {
      synchronized (this.lifecycleLock) {
        this.stepStarting = false;
        this.startupThread = null;
        this.lifecycleLock.notifyAll();
      }
    }
  }

  private boolean beginStartupStep() {
    synchronized (this.lifecycleLock) {
      if (this.stopping) {
        return false;
      }
      this.stepStarting = true;
      return true;
    }
  }

  private Throwable invokeStart(final ApplicationLifecycle lifecycle, final ApplicationContext context) {
    try {
      lifecycle.start(context);
      return null;
    } catch (final Throwable failure) {
      return failure;
    }
  }

  private boolean completeStartupStep(final ApplicationLifecycle lifecycle, final ApplicationContext context) {
    final boolean stopOrphan;
    final boolean continueStartup;
    synchronized (this.lifecycleLock) {
      this.stepStarting = false;
      if (this.stopClaimed) {
        stopOrphan = true;
        continueStartup = false;
      } else {
        this.activeLifecycles.add(lifecycle);
        this.started = List.copyOf(this.activeLifecycles);
        stopOrphan = false;
        continueStartup = !this.stopping;
      }
      this.lifecycleLock.notifyAll();
    }

    if (stopOrphan) {
      this.stopOne(lifecycle, context, null);
    }
    return continueStartup;
  }

  private void rollbackStartupFailure(
    final ApplicationLifecycle lifecycle,
    final ApplicationContext context,
    final Throwable failure
  ) {
    final List<ApplicationLifecycle> rollback;
    synchronized (this.lifecycleLock) {
      this.stepStarting = false;
      this.rollingBack = true;
      this.stopping = true;
      this.stopClaimed = true;
      this.stopThread = Thread.currentThread();
      rollback = new ArrayList<>(this.activeLifecycles);
      this.activeLifecycles.clear();
      this.started = List.of();
    }

    try {
      log.error("Failed to start lifecycle participant {}", lifecycle.getClass().getName(), failure);
      this.removeShutdownHook();
      this.stopAll(rollback, context, failure);
    } finally {
      synchronized (this.lifecycleLock) {
        this.rollingBack = false;
        this.stopCompleted = true;
        this.stopThread = null;
        this.lifecycleLock.notifyAll();
      }
      this.shutdownLatch.countDown();
    }
  }

  private boolean hasKeepAlive() {
    return this.started.stream().anyMatch(ApplicationLifecycle::keepAlive);
  }

  private void registerShutdownHook() {
    synchronized (this.lifecycleLock) {
      if (!this.shutdownHookEnabled || this.stopping || this.shutdownHook != null) {
        return;
      }

      final Thread hook = new Thread(this::stopFromHook, "iridium-shutdown");
      Runtime.getRuntime().addShutdownHook(hook);
      this.shutdownHook = hook;
    }
  }

  private void removeShutdownHook() {
    final Thread hook;
    synchronized (this.lifecycleLock) {
      hook = this.shutdownHook;
      this.shutdownHook = null;
    }

    if (hook == null) {
      return;
    }

    try {
      Runtime.getRuntime().removeShutdownHook(hook);
    } catch (final IllegalStateException ignored) {
      // JVM shutdown is already in progress.
    }
  }

  private void stopInternal() {
    final List<ApplicationLifecycle> running;
    synchronized (this.lifecycleLock) {
      this.stopping = true;

      if (this.startupThread != Thread.currentThread()) {
        while (this.stepStarting || this.rollingBack) {
          if (!this.waitOnLifecycleLock()) {
            break;
          }
        }
      }

      if (this.stopClaimed) {
        if (this.stopThread != Thread.currentThread()) {
          while (!this.stopCompleted) {
            if (!this.waitOnLifecycleLock()) {
              break;
            }
          }
        }
        return;
      }

      this.stopClaimed = true;
      this.stopThread = Thread.currentThread();
      running = new ArrayList<>(this.activeLifecycles);
      this.activeLifecycles.clear();
      this.started = List.of();
    }

    try {
      this.stopAll(running, ApplicationContext.wrap(BeanPool.instance()), null);
      if (this.clearBeansOnStop) {
        BeanPool.instance().clear();
      }
    } finally {
      synchronized (this.lifecycleLock) {
        this.stopCompleted = true;
        this.stopThread = null;
        this.lifecycleLock.notifyAll();
      }
      this.shutdownLatch.countDown();
    }
  }

  private boolean waitOnLifecycleLock() {
    try {
      this.lifecycleLock.wait();
      return true;
    } catch (final InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      return false;
    }
  }

  private void stopAll(
    final List<ApplicationLifecycle> running,
    final ApplicationContext context,
    final Throwable primary
  ) {
    for (int i = running.size() - 1; i >= 0; i--) {
      this.stopOne(running.get(i), context, primary);
    }
  }

  private void stopOne(
    final ApplicationLifecycle lifecycle,
    final ApplicationContext context,
    final Throwable primary
  ) {
    try {
      lifecycle.stop(context);
    } catch (final Throwable failure) {
      this.recordStopFailure(lifecycle, primary, failure);
    }
  }

  private void recordStopFailure(
    final ApplicationLifecycle lifecycle,
    final Throwable primary,
    final Throwable failure
  ) {
    if (primary != null) {
      primary.addSuppressed(failure);
      return;
    }

    log.error("Failed to stop lifecycle participant {}", lifecycle.getClass().getName(), failure);
  }

  @SuppressWarnings("unchecked")
  private <T extends Throwable> void rethrow(final Throwable failure) throws T {
    throw (T) failure;
  }

  /**
   * Fluent builder for configuring {@link Iridium} bootstrap behavior.
   */
  public static final class Builder {

    private String[] args = new String[0];
    private boolean banner = true;
    private boolean shutdownHook = true;
    private Consumer<BeanPool> beanCustomizer;
    private boolean clearBeansOnStop = false;

    private Builder() {
    }

    /**
     * Sets command-line arguments passed to {@link ConfigInitializer} providers.
     *
     * @param args the command-line arguments
     * @return this builder
     */
    public Builder args(final String... args) {
      this.args = args == null ? new String[0] : args.clone();
      return this;
    }

    /**
     * Controls whether the startup banner is printed.
     *
     * @param enabled {@code true} to print the banner
     * @return this builder
     */
    public Builder banner(final boolean enabled) {
      this.banner = enabled;
      return this;
    }

    /**
     * Controls whether a JVM shutdown hook is registered on start.
     *
     * @param enabled {@code true} to register the shutdown hook
     * @return this builder
     */
    public Builder shutdownHook(final boolean enabled) {
      this.shutdownHook = enabled;
      return this;
    }

    /**
     * Registers a callback invoked after {@link io.iridium4j.core.bean.BeanRegistrar}
     * loading and before {@link BeanPool#ready()}.
     *
     * @param customizer the bean pool customizer
     * @return this builder
     */
    public Builder customizeBeans(final Consumer<BeanPool> customizer) {
      this.beanCustomizer = customizer;
      return this;
    }

    /**
     * Controls whether {@link BeanPool#instance()} is cleared during
     * {@link #stop()}.
     *
     * @param enabled {@code true} to clear beans on stop
     * @return this builder
     */
    public Builder clearBeansOnStop(final boolean enabled) {
      this.clearBeansOnStop = enabled;
      return this;
    }

    /**
     * Builds the configured {@link Iridium} instance.
     *
     * @return the configured bootstrap instance
     */
    public Iridium build() {
      return new Iridium(
        this.args,
        this.banner,
        this.shutdownHook,
        this.beanCustomizer,
        this.clearBeansOnStop
      );
    }
  }
}
