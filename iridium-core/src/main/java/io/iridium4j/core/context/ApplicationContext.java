package io.iridium4j.core.context;

import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.config.ConfigInitializer;
import io.iridium4j.core.lifecycle.ApplicationLifecycle;
import io.iridium4j.core.util.ClassLoaderUtils;
import io.iridium4j.core.util.ServiceUtils;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Isolated runtime container owning a dedicated {@link BeanPool} and the set of
 * {@link ApplicationLifecycle} participants started for that container.
 *
 * <p>Multiple {@code ApplicationContext} instances may coexist in the same JVM
 * without colliding over static global state, making it suitable both for
 * embedded applications and concurrent tests.
 */
@Slf4j
public final class ApplicationContext implements AutoCloseable {

  private final BeanPool beans;
  private final String[] args;
  private final Map<String, String> properties;
  private final Map<Class<?>, Object> overrides;
  private final List<Consumer<BeanPool>> beanCustomizers;
  private final boolean lifecyclesEnabled;
  private final Predicate<ApplicationLifecycle> lifecycleFilter;
  private final List<Consumer<ApplicationContext>> afterStartHooks;
  private final ClassLoader classLoader;
  private final boolean shutdownHookEnabled;
  private final boolean wrapped;
  private final AtomicBoolean closed = new AtomicBoolean(false);
  private volatile List<ApplicationLifecycle> started = List.of();
  private volatile Thread shutdownHook;

  private ApplicationContext(
      final BeanPool beans,
      final String[] args,
      final Map<String, String> properties,
      final Map<Class<?>, Object> overrides,
      final List<Consumer<BeanPool>> beanCustomizers,
      final boolean lifecyclesEnabled,
      final Predicate<ApplicationLifecycle> lifecycleFilter,
      final List<Consumer<ApplicationContext>> afterStartHooks,
      final ClassLoader classLoader,
      final boolean shutdownHookEnabled,
      final boolean wrapped
  ) {
    this.beans = beans;
    this.args = args;
    this.properties = properties;
    this.overrides = overrides;
    this.beanCustomizers = beanCustomizers;
    this.lifecyclesEnabled = lifecyclesEnabled;
    this.lifecycleFilter = lifecycleFilter;
    this.afterStartHooks = afterStartHooks;
    this.classLoader = classLoader;
    this.shutdownHookEnabled = shutdownHookEnabled;
    this.wrapped = wrapped;
  }

  /**
   * Returns a fluent builder for configuring and starting a new isolated
   * {@link ApplicationContext}.
   *
   * @return a new builder
   */
  public static Builder builder() {
    return new Builder();
  }

  /**
   * Starts a new isolated {@link ApplicationContext} with default settings and
   * the given command-line arguments.
   *
   * @param args command-line arguments passed to {@link ConfigInitializer} providers
   * @return the started application context
   */
  public static ApplicationContext start(final String... args) {
    return builder().args(args).start();
  }

  /**
   * Creates a lightweight {@link ApplicationContext} view backed by an existing
   * {@link BeanPool} without owning its lifecycle or clearing it on close.
   *
   * <p>Intended for bootstrap adapters such as the CLI runner that manage a
   * pre-existing pool directly.
   *
   * @param pool the backing bean pool
   * @return a context view delegating bean lookups to {@code pool}
   */
  public static ApplicationContext wrap(final @NonNull BeanPool pool) {
    return new ApplicationContext(
        pool,
        new String[0],
        Map.of(),
        Map.of(),
        List.of(),
        false,
      _ -> true,
        List.of(),
        ClassLoaderUtils.current(ApplicationContext.class),
        false,
        true
    );
  }

  /**
   * Returns the {@link BeanPool} owned by this context.
   *
   * @return the context's bean pool
   */
  public BeanPool beans() {
    return this.beans;
  }

  /**
   * Returns the single bean assignable to {@code type}.
   *
   * @param type requested bean type
   * @param <T>  requested bean type
   * @return the unique matching bean
   * @throws IllegalStateException if no bean or more than one bean matches
   */
  public <T> T get(final Class<T> type) {
    return this.beans.get(type);
  }

  /**
   * Returns the bean registered under {@code name}, or {@code null} when absent.
   *
   * @param name registered bean name
   * @param <T>  expected bean type
   * @return the bean, or {@code null}
   */
  public <T> T get(final String name) {
    return this.beans.get(name);
  }

  /**
   * Returns the single bean assignable to {@code type}, or empty when absent.
   *
   * @param type requested bean type
   * @param <T>  requested bean type
   * @return the matching bean, if present
   */
  public <T> Optional<T> find(final Class<T> type) {
    return this.beans.find(type);
  }

  /**
   * Returns all beans assignable to {@code type} in registration order.
   *
   * @param type requested bean type
   * @param <T>  requested bean type
   * @return immutable list of matching beans
   */
  public <T> List<T> all(final Class<T> type) {
    return this.beans.all(type);
  }

  /**
   * Reports whether any started {@link ApplicationLifecycle} participant
   * requests the JVM process to remain alive until shutdown.
   *
   * @return {@code true} if at least one started lifecycle requests keep-alive
   */
  public boolean hasKeepAlive() {
    return this.started.stream().anyMatch(ApplicationLifecycle::keepAlive);
  }

  /**
   * Reports whether this context has been closed.
   *
   * @return {@code true} after {@link #close()} has been invoked
   */
  public boolean isClosed() {
    return this.closed.get();
  }

  /**
   * Reinitializes the context's bean pool and notifies active (or discovered)
   * {@link ApplicationLifecycle} participants in ascending priority order.
   * Restores the previous bean pool state if reloading fails.
   */
  public void reload() {
    if (this.closed.get()) {
      throw new IllegalStateException("Cannot reload a closed ApplicationContext");
    }

    final BeanPool.Snapshot previous = this.beans.snapshot();
    try {
      this.initializeBeans();

      if (this.lifecyclesEnabled) {
        final List<ApplicationLifecycle> targets = this.started.isEmpty()
            ? this.discoverLifecycles()
            : this.started;

        for (final ApplicationLifecycle lifecycle : targets) {
          lifecycle.reload(this);
        }
      }
    } catch (final RuntimeException | Error failure) {
      this.beans.restore(previous);
      throw failure;
    }
  }

  /**
   * Stops all started {@link ApplicationLifecycle} participants in reverse
   * startup order, removes any installed shutdown hook, and clears the isolated
   * bean pool. Safe to invoke multiple times.
   */
  @Override
  public void close() {
    this.removeShutdownHook();
    this.stopInternal();
  }

  private void startInternal() {
    try {
      this.initializeBeans();

      if (this.lifecyclesEnabled) {
        final List<ApplicationLifecycle> discovered = this.discoverLifecycles();
        final List<ApplicationLifecycle> running = new ArrayList<>(discovered.size());
        for (final ApplicationLifecycle lifecycle : discovered) {
          try {
            lifecycle.start(this);
            running.add(lifecycle);
          } catch (final RuntimeException | Error failure) {
            this.stopAll(running, failure);
            throw failure;
          }
        }
        this.started = List.copyOf(running);
      }

      for (final Consumer<ApplicationContext> hook : this.afterStartHooks) {
        hook.accept(this);
      }

      if (this.shutdownHookEnabled && !this.started.isEmpty()) {
        final Thread hook = new Thread(this::stopFromHook, "iridium-context-shutdown");
        this.shutdownHook = hook;
        Runtime.getRuntime().addShutdownHook(hook);
      }
    } catch (final RuntimeException | Error failure) {
      final List<ApplicationLifecycle> running = this.started;
      this.started = List.of();
      if (!running.isEmpty()) {
        this.stopAll(running, failure);
      }
      if (!this.wrapped) {
        this.beans.clear();
      }
      this.closed.set(true);
      throw failure;
    }
  }

  private void initializeBeans() {
    this.beans.clear();
    this.beans.loadRegistrars(this.classLoader);

    for (final ConfigInitializer initializer : ServiceLoader.load(ConfigInitializer.class, this.classLoader)) {
      initializer.initialize(this.beans, this.args, this.properties);
    }

    this.beans.put("applicationContext", this);
    this.beans.put("beanPool", this.beans);

    for (final Consumer<BeanPool> customizer : this.beanCustomizers) {
      customizer.accept(this.beans);
    }
    for (final Map.Entry<Class<?>, Object> override : this.overrides.entrySet()) {
      replaceUnchecked(this.beans, override.getKey(), override.getValue());
    }

    this.beans.ready();
  }

  @SuppressWarnings("unchecked")
  private static <T> void replaceUnchecked(final BeanPool pool, final Class<?> type, final Object value) {
    pool.replace((Class<T>) type, (T) value);
  }

  private List<ApplicationLifecycle> discoverLifecycles() {
    final List<ApplicationLifecycle> lifecycles = new ArrayList<>();
    final Set<Class<?>> beanTypes = new HashSet<>();

    for (final ApplicationLifecycle lifecycle : this.beans.all(ApplicationLifecycle.class)) {
      lifecycles.add(lifecycle);
      beanTypes.add(lifecycle.getClass());
    }

    for (final ApplicationLifecycle lifecycle : ServiceUtils.loadAll(ApplicationLifecycle.class, this.classLoader)) {
      if (!beanTypes.contains(lifecycle.getClass())) {
        lifecycles.add(lifecycle);
      }
    }

    final List<ApplicationLifecycle> filtered = new ArrayList<>(lifecycles.size());
    for (final ApplicationLifecycle lifecycle : lifecycles) {
      if (this.lifecycleFilter.test(lifecycle)) {
        filtered.add(lifecycle);
      }
    }

    filtered.sort(Comparator.comparingInt(ApplicationLifecycle::priority));
    return filtered;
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
    if (!this.closed.compareAndSet(false, true)) {
      return;
    }

    final List<ApplicationLifecycle> running = this.started;
    this.started = List.of();
    this.stopAll(running, null);
    if (!this.wrapped) {
      this.beans.clear();
    }
  }

  private void stopAll(final List<ApplicationLifecycle> running, final Throwable primary) {
    for (int i = running.size() - 1; i >= 0; i--) {
      final ApplicationLifecycle lifecycle = running.get(i);
      try {
        lifecycle.stop(this);
      } catch (final RuntimeException | Error failure) {
        if (primary != null) {
          primary.addSuppressed(failure);
        } else {
          log.error("Failed to stop lifecycle participant {}", lifecycle.getClass().getName(), failure);
        }
      }
    }
  }

  /**
   * Fluent builder for configuring and starting an isolated
   * {@link ApplicationContext}.
   */
  public static final class Builder {

    private String[] args = new String[0];
    private final Map<String, String> defaultProperties = new LinkedHashMap<>();
    private final Map<String, String> explicitProperties = new LinkedHashMap<>();
    private final List<String> profiles = new ArrayList<>();
    private final Map<Class<?>, Object> overrides = new LinkedHashMap<>();
    private final List<Consumer<BeanPool>> beanCustomizers = new ArrayList<>();
    private boolean lifecycles = true;
    private Predicate<ApplicationLifecycle> lifecycleFilter = lifecycle -> true;
    private final List<Consumer<ApplicationContext>> afterStartHooks = new ArrayList<>();
    private ClassLoader classLoader;
    private boolean shutdownHook = false;

    private Builder() {
    }

    /**
     * Sets command-line arguments passed to {@link ConfigInitializer} providers.
     *
     * @param args raw command-line arguments
     * @return this builder
     */
    public Builder args(final String... args) {
      this.args = args == null ? new String[0] : args.clone();
      return this;
    }

    /**
     * Sets a high-precedence configuration property override for this context.
     *
     * @param key   configuration property key
     * @param value configuration property value
     * @return this builder
     */
    public Builder property(final String key, final String value) {
      Objects.requireNonNull(key, "key must not be null");
      Objects.requireNonNull(value, "value must not be null");
      this.explicitProperties.put(key, value);
      return this;
    }

    /**
     * Sets a fallback configuration property that applies unless overridden by
     * {@link #property(String, String)} or {@link #properties(Map)}.
     *
     * @param key   configuration property key
     * @param value fallback configuration property value
     * @return this builder
     */
    public Builder defaultProperty(final String key, final String value) {
      Objects.requireNonNull(key, "key must not be null");
      Objects.requireNonNull(value, "value must not be null");
      this.defaultProperties.putIfAbsent(key, value);
      return this;
    }

    /**
     * Sets multiple high-precedence configuration property overrides.
     *
     * @param values key/value property map
     * @return this builder
     */
    public Builder properties(final Map<String, String> values) {
      Objects.requireNonNull(values, "values must not be null");
      values.forEach(this::property);
      return this;
    }

    /**
     * Activates one or more configuration profiles ({@code iridium.profiles}).
     *
     * @param profiles active profile names
     * @return this builder
     */
    public Builder profiles(final String... profiles) {
      if (profiles != null) {
        for (final String profile : profiles) {
          if (profile != null && !profile.isBlank()) {
            this.profiles.add(profile.trim());
          }
        }
      }
      return this;
    }

    /**
     * Replaces any bean matching {@code type} with {@code instance} prior to
     * {@link BeanPool#ready()}.
     *
     * @param type     bean type to override
     * @param instance replacement bean instance
     * @param <T>      bean type
     * @return this builder
     */
    public <T> Builder override(final Class<T> type, final T instance) {
      Objects.requireNonNull(type, "type must not be null");
      Objects.requireNonNull(instance, "instance must not be null");
      this.overrides.put(type, instance);
      return this;
    }

    /**
     * Appends a {@link BeanPool} customizer invoked after registrars,
     * configuration initialization, and overrides, and before
     * {@link BeanPool#ready()}.
     *
     * @param customizer bean pool customizer
     * @return this builder
     */
    public Builder customizeBeans(final Consumer<BeanPool> customizer) {
      Objects.requireNonNull(customizer, "customizer must not be null");
      this.beanCustomizers.add(customizer);
      return this;
    }

    /**
     * Controls whether discovered {@link ApplicationLifecycle} participants are
     * started. Defaults to {@code true}.
     *
     * @param enabled {@code true} to start lifecycles
     * @return this builder
     */
    public Builder lifecycles(final boolean enabled) {
      this.lifecycles = enabled;
      return this;
    }

    /**
     * Composes a predicate that filters which {@link ApplicationLifecycle}
     * participants are started. Multiple calls are combined with logical AND.
     *
     * @param filter lifecycle inclusion predicate
     * @return this builder
     */
    public Builder lifecycleFilter(final Predicate<ApplicationLifecycle> filter) {
      Objects.requireNonNull(filter, "filter must not be null");
      this.lifecycleFilter = this.lifecycleFilter.and(filter);
      return this;
    }

    /**
     * Appends a callback invoked immediately after all enabled lifecycles have
     * started.
     *
     * @param hook post-startup callback
     * @return this builder
     */
    public Builder afterStart(final Consumer<ApplicationContext> hook) {
      Objects.requireNonNull(hook, "hook must not be null");
      this.afterStartHooks.add(hook);
      return this;
    }

    /**
     * Sets the {@link ClassLoader} used to discover registrars, config
     * initializers, and lifecycles.
     *
     * @param classLoader class loader to use
     * @return this builder
     */
    public Builder classLoader(final ClassLoader classLoader) {
      this.classLoader = classLoader;
      return this;
    }

    /**
     * Controls whether a JVM shutdown hook is installed for this context.
     * Defaults to {@code false}.
     *
     * @param enabled {@code true} to register a shutdown hook
     * @return this builder
     */
    public Builder shutdownHook(final boolean enabled) {
      this.shutdownHook = enabled;
      return this;
    }

    /**
     * Builds and starts the configured {@link ApplicationContext}.
     *
     * @return the started context
     */
    public ApplicationContext start() {
      final Map<String, String> mergedProperties = new LinkedHashMap<>(this.defaultProperties);
      mergedProperties.putAll(this.explicitProperties);
      if (!this.profiles.isEmpty() && !this.explicitProperties.containsKey("iridium.profiles")) {
        mergedProperties.put("iridium.profiles", String.join(",", this.profiles));
      }

      final ClassLoader effectiveLoader = this.classLoader != null
          ? this.classLoader
          : ClassLoaderUtils.current(ApplicationContext.class);

      final ApplicationContext context = new ApplicationContext(
          BeanPool.create(),
          this.args.clone(),
          Map.copyOf(mergedProperties),
          Map.copyOf(this.overrides),
          List.copyOf(this.beanCustomizers),
          this.lifecycles,
          this.lifecycleFilter,
          List.copyOf(this.afterStartHooks),
          effectiveLoader,
          this.shutdownHook,
          false
      );

      context.startInternal();
      return context;
    }
  }
}
