package io.iridium4j;

import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.config.ConfigInitializer;
import io.iridium4j.core.context.ApplicationContext;
import io.iridium4j.core.lifecycle.ApplicationLifecycle;
import io.iridium4j.core.util.ServiceUtils;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Application bootstrap that prepares configuration, initializes the bean pool,
 * starts discovered {@link ApplicationLifecycle} participants, manages shutdown
 * orchestration, and blocks while any participant requests keep-alive.
 */
@Slf4j
public final class Iridium implements AutoCloseable {

  private final String[] args;
  private final boolean banner;
  private final boolean shutdownHookEnabled;
  private final Consumer<BeanPool> beanCustomizer;
  private final boolean clearBeansOnStop;
  private final CountDownLatch shutdownLatch = new CountDownLatch(1);
  private final AtomicBoolean stopped = new AtomicBoolean(false);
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
      final boolean clearBeansOnStop) {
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
   * registers this instance in {@link BeanPool}, starts discovered
   * {@link ApplicationLifecycle} participants in ascending priority order, and
   * installs the JVM shutdown hook.
   */
  public void start() {
    this.prepareConfig();
    if (this.banner) {
      Banner.print();
    }
    this.initializeBeans();

    final var lifecycles = this.discoverLifecycles();
    final List<ApplicationLifecycle> running = this.startLifecycles(lifecycles);
    this.started = List.copyOf(running);
    if (this.shutdownHookEnabled) {
      this.registerShutdownHook(running);
    }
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
   * Reinitializes the bean pool, re-registers this instance, and notifies
   * active (or discovered) {@link ApplicationLifecycle} participants in
   * ascending priority order. Restores the previous bean pool state if
   * reloading fails.
   */
  public void reload() {
    final BeanPool.Snapshot previous = BeanPool.instance().snapshot();
    try {
      this.initializeBeans();

      final ApplicationContext context = ApplicationContext.wrap(BeanPool.instance());
      final List<ApplicationLifecycle> targets = this.started.isEmpty()
        ? this.discoverLifecycles()
        : this.started;

      targets.forEach(lifecycle -> lifecycle.reload(context));
    } catch (final RuntimeException | Error failure) {
      BeanPool.instance().restore(previous);
      throw failure;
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
    BeanPool.instance().put("iridium", this);
  }

  private List<ApplicationLifecycle> startLifecycles(final List<ApplicationLifecycle> lifecycles) {
    final ApplicationContext context = ApplicationContext.wrap(BeanPool.instance());
    final List<ApplicationLifecycle> running = new ArrayList<>(lifecycles.size());
    for (final ApplicationLifecycle lifecycle : lifecycles) {
      this.startOne(lifecycle, context, running);
    }

    return running;
  }

  private void startOne(
    final ApplicationLifecycle lifecycle,
    final ApplicationContext context,
    final List<ApplicationLifecycle> running) {
    try {
      lifecycle.start(context);
      running.add(lifecycle);
    } catch (final RuntimeException | Error e) {
      this.stopAll(running, context, e);
      throw e;
    }
  }

  private boolean hasKeepAlive() {
    return this.started.stream().anyMatch(ApplicationLifecycle::keepAlive);
  }

  private void registerShutdownHook(final List<ApplicationLifecycle> running) {
    if (running.isEmpty()) {
      return;
    }

    final Thread hook = new Thread(this::stopFromHook, "iridium-shutdown");
    this.shutdownHook = hook;
    Runtime.getRuntime().addShutdownHook(hook);
  }

  private void removeShutdownHook() {
    final Thread hook = this.shutdownHook;
    this.shutdownHook = null;

    if (hook == null) {
      return;
    }

    try {
      Runtime.getRuntime().removeShutdownHook(hook);
    } catch (final IllegalStateException ignored) {
      // JVM shutdown is already in progress.
    }
  }

  private void stopFromHook() {
    this.shutdownHook = null;
    this.stopInternal();
  }

  private void stopInternal() {
    if (!this.stopped.compareAndSet(false, true)) {
      return;
    }

    final List<ApplicationLifecycle> running = this.started;
    this.started = List.of();
    this.stopAll(running, ApplicationContext.wrap(BeanPool.instance()), null);
    if (this.clearBeansOnStop) {
      BeanPool.instance().clear();
    }
    this.shutdownLatch.countDown();
  }

  private void stopAll(
    final List<ApplicationLifecycle> running,
    final ApplicationContext context,
    final Throwable primary) {
    for (int i = running.size() - 1; i >= 0; i--) {
      this.stopOne(running.get(i), context, primary);
    }
  }

  private void stopOne(
    final ApplicationLifecycle lifecycle,
    final ApplicationContext context,
    final Throwable primary) {
    try {
      lifecycle.stop(context);
    } catch (final RuntimeException | Error failure) {
      this.recordStopFailure(lifecycle, primary, failure);
    }
  }

  private void recordStopFailure(
    final ApplicationLifecycle lifecycle,
    final Throwable primary,
    final Throwable failure) {
    if (primary != null) {
      primary.addSuppressed(failure);
      return;
    }

    log.error("Failed to stop lifecycle participant {}", lifecycle.getClass().getName(), failure);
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
     * Registers a callback invoked after {@link BeanRegistrar} loading and
     * before {@link BeanPool#ready()}.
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
