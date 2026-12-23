package cc.asylum.iridium;

import cc.asylum.iridium.core.bean.BeanPool;
import cc.asylum.iridium.core.config.ConfigInitializer;
import cc.asylum.iridium.core.lifecycle.ApplicationLifecycle;
import cc.asylum.iridium.core.util.ServiceUtils;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Application bootstrap that prepares configuration, initializes the bean pool,
 * starts discovered {@link ApplicationLifecycle} participants, manages shutdown
 * orchestration, and blocks while any participant requests keep-alive.
 */
@Slf4j
public final class Iridium implements AutoCloseable {

  private final String[] args;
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
    this.args = args == null ? new String[0] : args.clone();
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
    Banner.print();
    this.initializeBeans();

    final var lifecycles = this.discoverLifecycles();
    final List<ApplicationLifecycle> running = this.startLifecycles(lifecycles);
    this.started = List.copyOf(running);
    this.registerShutdownHook(running);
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

      final List<ApplicationLifecycle> targets = this.started.isEmpty()
        ? this.discoverLifecycles()
        : this.started;

      targets.forEach(ApplicationLifecycle::reload);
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
    BeanPool.initialize();
    BeanPool.instance().put("iridium", this);
  }

  private List<ApplicationLifecycle> startLifecycles(final List<ApplicationLifecycle> lifecycles) {
    final List<ApplicationLifecycle> running = new ArrayList<>(lifecycles.size());
    for (final ApplicationLifecycle lifecycle : lifecycles) {
      this.startOne(lifecycle, running);
    }

    return running;
  }

  private void startOne(
    final ApplicationLifecycle lifecycle,
    final List<ApplicationLifecycle> running) {
    try {
      lifecycle.start();
      running.add(lifecycle);
    } catch (final Exception e) {
      this.stopAll(running, e);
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
    this.stopAll(running, null);
    this.shutdownLatch.countDown();
  }

  private void stopAll(final List<ApplicationLifecycle> running, final Throwable primary) {
    for (int i = running.size() - 1; i >= 0; i--) {
      this.stopOne(running.get(i), primary);
    }
  }

  private void stopOne(final ApplicationLifecycle lifecycle, final Throwable primary) {
    try {
      lifecycle.stop();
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
}
