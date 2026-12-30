package io.iridium4j.core.bean;

import io.iridium4j.core.annotation.Internal;
import io.iridium4j.core.component.Component;
import lombok.NonNull;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Central registry of managed beans, keyed by name and resolved by type.
 *
 * <p>The pool is a process-wide singleton (with isolated instances available
 * via {@link #create()}). Beans may be registered eagerly via
 * {@link #put(String, Object)}, lazily via
 * {@link #register(String, Class, Supplier)}, as fallback defaults via
 * {@link #registerDefault(String, Class, Supplier)}, or conditionally via
 * {@link #registerConditional(String, Class, boolean, Predicate, Supplier)}.
 *
 * <p>Conditional predicates are evaluated lazily after all registrars and
 * customizers (such as configuration initializers) have run. Default beans are
 * automatically shadowed whenever any active non-default bean matches the same
 * lookup type or name.
 */
@Internal
@Component
public final class BeanPool {

  private static final BeanPool INSTANCE = new BeanPool(false);
  private static final Object AMBIGUOUS = new Object();

  private final boolean inspection;
  private volatile State state = new State();
  private String activeRegistrar;

  private BeanPool() {
    this(false);
  }

  private BeanPool(final boolean inspection) {
    this.inspection = inspection;
  }

  /**
   * Registers a bean instance under the given name, replacing any existing entry.
   *
   * @param name the bean name
   * @param bean the bean instance
   */
  public synchronized void put(final String name, final Object bean) {
    Objects.requireNonNull(name, "name must not be null");
    Objects.requireNonNull(bean, "bean must not be null");
    final State current = this.state;
    current.entries.put(name, bean);
    current.defaultNames.remove(name);
    current.order.add(name);
    current.byType.clear();
  }

  /**
   * Registers a framework built-in bean instance under {@code name}, rejecting
   * any conflicting user bean whose declared or runtime type is incompatible
   * with {@code instance}.
   *
   * @param name     the built-in bean name
   * @param instance the built-in bean instance
   * @throws IllegalStateException if an incompatible bean is already registered under {@code name}
   */
  public synchronized void putBuiltIn(final String name, final Object instance) {
    Objects.requireNonNull(name, "name must not be null");
    Objects.requireNonNull(instance, "instance must not be null");

    final State current = this.state;
    final Object existing = current.entries.get(name);
    if (existing != null) {
      final Class<?> existingType = this.typeOf(existing);
      final Class<?> instanceType = instance.getClass();
      if (!existingType.isAssignableFrom(instanceType) && !instanceType.isAssignableFrom(existingType)) {
        throw new IllegalStateException(
          "Built-in bean name '" + name + "' conflicts with existing bean of type '"
            + existingType.getName() + "' (expected compatible with '" + instanceType.getName() + "')"
        );
      }
    }

    this.put(name, instance);
  }

  /**
   * Removes every entry (eager instance or lazy factory) assignable to
   * {@code type} and registers {@code replacement} under the first removed
   * entry's name (or the decapitalized simple name of {@code type} if none
   * existed).
   *
   * @param type        the bean type to replace
   * @param replacement the replacement instance
   * @param <T>         the bean type
   */
  public synchronized <T> void replace(
    final @NonNull Class<T> type,
    final @NonNull T replacement
  ) {
    final State current = this.state;
    final String targetName = this.removeMatching(current, type);
    final String name = targetName != null ? targetName : this.defaultBeanName(type);
    current.entries.put(name, replacement);
    current.defaultNames.remove(name);
    current.order.add(name);
    current.byType.clear();
  }

  /**
   * Removes every entry (eager instance or lazy factory) assignable to
   * {@code type} and registers {@code replacement} under {@code name}.
   *
   * @param type        the bean type to replace
   * @param name        the bean name for the replacement entry
   * @param replacement the replacement instance
   * @param <T>         the bean type
   */
  public synchronized <T> void replace(
    final @NonNull Class<T> type,
    final @NonNull String name,
    final @NonNull T replacement
  ) {
    final State current = this.state;
    this.removeMatching(current, type);
    current.entries.put(name, replacement);
    current.defaultNames.remove(name);
    current.order.add(name);
    current.byType.clear();
  }

  private String removeMatching(final State current, final Class<?> type) {
    String firstRemoved = null;
    final var iterator = current.order.iterator();
    while (iterator.hasNext()) {
      final String name = iterator.next();
      final Object entry = current.entries.get(name);
      if (entry != null && this.matches(type, entry)) {
        if (firstRemoved == null) {
          firstRemoved = name;
        }
        iterator.remove();
        current.entries.remove(name);
        current.defaultNames.remove(name);
      }
    }
    return firstRemoved;
  }

  private String defaultBeanName(final Class<?> type) {
    final String simple = type.getSimpleName();
    if (simple.isEmpty()) {
      return type.getName();
    }

    return Character.toLowerCase(simple.charAt(0)) + simple.substring(1);
  }

  /**
   * Registers a lazy bean factory under the given name.
   *
   * @param name    the bean name
   * @param type    the declared bean type used for type-based lookups before instantiation
   * @param factory the supplier that creates the bean instance
   * @param <T>     the bean type
   * @throws IllegalStateException if a non-default bean is already registered under {@code name}
   */
  public synchronized <T> void register(
    final String name,
    final Class<T> type,
    final Supplier<? extends T> factory
  ) {
    this.registerInternal(name, type, false, null, factory);
  }

  /**
   * Registers a fallback default lazy bean factory under {@code name}.
   *
   * <p>If a non-default bean already occupies {@code name}, this call is a
   * no-op (or attaches as a fallback if the existing entry is conditional). If
   * another active non-default bean later matches the same lookup type, this
   * default bean is automatically shadowed.
   *
   * @param name    the bean name
   * @param type    the declared bean type
   * @param factory the supplier that creates the bean instance
   * @param <T>     the bean type
   */
  public synchronized <T> void registerDefault(
    final String name,
    final Class<T> type,
    final Supplier<? extends T> factory
  ) {
    this.registerInternal(name, type, true, null, factory);
  }

  /**
   * Registers a conditionally active lazy bean factory under {@code name}.
   *
   * <p>{@code condition} is evaluated lazily when {@link #ready()} runs or when
   * beans are looked up, ensuring configuration overrides installed after
   * {@link #loadRegistrars(ClassLoader)} are respected.
   *
   * @param name        the bean name
   * @param type        the declared bean type
   * @param defaultBean whether this bean acts as a fallback default bean
   * @param condition   predicate evaluated against this pool (may be {@code null} for unconditional)
   * @param factory     the supplier that creates the bean instance
   * @param <T>         the bean type
   */
  public synchronized <T> void registerConditional(
    final String name,
    final Class<T> type,
    final boolean defaultBean,
    final Predicate<BeanPool> condition,
    final Supplier<? extends T> factory
  ) {
    this.registerInternal(name, type, defaultBean, condition, factory);
  }

  private <T> void registerInternal(
    final String name,
    final Class<T> type,
    final boolean defaultBean,
    final Predicate<BeanPool> condition,
    final Supplier<? extends T> factory
  ) {
    Objects.requireNonNull(name, "name must not be null");
    Objects.requireNonNull(type, "type must not be null");
    Objects.requireNonNull(factory, "factory must not be null");

    final State current = this.state;
    current.registeredBeans.add(new RegisteredBeanInfo(name, type, this.activeRegistrar, false, defaultBean));

    final Factory<T> incoming = new Factory<>(type, factory, defaultBean, condition, null);
    final Object existing = current.entries.get(name);
    if (existing != null) {
      final boolean existingIsDefault = this.isRawDefault(current, name, existing);
      if (defaultBean && !existingIsDefault) {
        if (existing instanceof final Factory<?> existingFactory && existingFactory.condition() != null) {
          current.entries.put(name, existingFactory.withFallback(incoming));
          current.byType.clear();
        }
        return;
      }
      if (!defaultBean && existingIsDefault) {
        final Factory<?> fallback = existing instanceof final Factory<?> existingFactory ? existingFactory : null;
        final Factory<T> replacement = condition != null && fallback != null
          ? incoming.withFallback(fallback)
          : incoming;
        current.entries.put(name, replacement);
        current.defaultNames.remove(name);
        current.order.add(name);
        current.byType.clear();
        return;
      }
      if (!this.inspection) {
        throw new IllegalStateException(
          "Duplicate bean name '" + name + "': cannot register '" + type.getName()
            + "' because '" + this.typeNameOf(existing) + "' is already registered"
        );
      }
    }

    current.entries.put(name, incoming);
    if (defaultBean) {
      current.defaultNames.add(name);
    } else {
      current.defaultNames.remove(name);
    }
    current.order.add(name);
    current.byType.clear();
  }

  /**
   * Registers a synthetic lazy bean factory under {@code name} when absent.
   *
   * @param name    the bean name
   * @param type    the declared bean type
   * @param factory the supplier that creates the bean instance
   * @param <T>     the bean type
   * @throws IllegalStateException if an incompatible bean is already registered under {@code name}
   */
  public synchronized <T> void registerIfAbsent(
    final String name,
    final Class<T> type,
    final Supplier<? extends T> factory
  ) {
    Objects.requireNonNull(name, "name must not be null");
    Objects.requireNonNull(type, "type must not be null");
    Objects.requireNonNull(factory, "factory must not be null");

    final State current = this.state;
    current.registeredBeans.add(new RegisteredBeanInfo(name, type, this.activeRegistrar, true));

    final Object existing = current.entries.get(name);
    if (existing == null) {
      current.entries.put(name, new Factory<>(type, factory, false, null, null));
      current.order.add(name);
      current.byType.clear();
      return;
    }

    final Class<?> existingType = this.typeOf(existing);
    if (existingType == type) {
      return;
    }

    if (!this.inspection) {
      throw new IllegalStateException(
        "Duplicate bean name '" + name + "': cannot register '" + type.getName()
          + "' because '" + existingType.getName() + "' is already registered"
      );
    }
  }

  /**
   * Registers a callback to run once all beans in the pool have been
   * instantiated during {@link #initialize()} or {@link #ready()}.
   *
   * @param action the callback to execute
   */
  public synchronized void onReady(final Runnable action) {
    this.state.readyHooks.add(action);
  }

  /**
   * Removes every registered bean, factory, hook and cached type lookup.
   */
  public synchronized void clear() {
    this.state = new State();
  }

  /**
   * Returns the bean registered under the given name, instantiating its factory
   * if needed, or {@code null} when absent or inactive due to conditions.
   *
   * @param name the bean name
   * @param <T>  the expected bean type
   * @return the bean, or {@code null} when no active bean has that name
   */
  @SuppressWarnings("unchecked")
  public <T> T get(final String name) {
    if (name == null) {
      return null;
    }

    final State current = this.state;
    final Object entry = current.entries.get(name);
    if (entry == null) {
      return null;
    }

    if (!(entry instanceof Factory<?>)) {
      return (T) entry;
    }

    synchronized (this) {
      final State locked = this.state;
      final Object effective = this.effectiveEntryLocked(locked, name, locked.entries.get(name));
      if (effective == null) {
        return null;
      }
      return (T) this.resolveLocked(locked, name, effective);
    }
  }

  /**
   * Returns the single active bean assignable to the given type (shadowing
   * {@code @DefaultBean} entries whenever a non-default bean matches), or empty
   * if none is registered.
   *
   * @param type the requested bean type
   * @param <T>  the requested bean type
   * @return the unique matching bean, or {@link Optional#empty()} when none matches
   * @throws IllegalStateException if more than one active bean matches
   */
  public <T> Optional<T> find(final Class<T> type) {
    final State current = this.state;
    final Object cached = current.byType.get(type);
    if (cached != null) {
      if (cached == AMBIGUOUS) {
        throw this.ambiguous(current, type);
      }
      return Optional.of(type.cast(cached));
    }

    synchronized (this) {
      final State locked = this.state;
      final Object lockedCached = locked.byType.get(type);
      if (lockedCached != null) {
        if (lockedCached == AMBIGUOUS) {
          throw this.ambiguous(locked, type);
        }
        return Optional.of(type.cast(lockedCached));
      }

      final List<ActiveMatch> matches = this.matchingEntriesLocked(locked, type);
      if (matches.isEmpty()) {
        return Optional.empty();
      }
      if (matches.size() > 1) {
        locked.byType.put(type, AMBIGUOUS);
        throw this.ambiguous(locked, type, matches.size());
      }

      final ActiveMatch match = matches.getFirst();
      final Object resolved = this.resolveLocked(locked, match.name(), match.entry());
      locked.byType.put(type, resolved);
      return Optional.of(type.cast(resolved));
    }
  }

  /**
   * Returns the single active bean assignable to the given type.
   *
   * @param type the requested bean type
   * @param <T>  the requested bean type
   * @return the unique matching bean
   * @throws IllegalStateException if no bean or more than one bean matches
   */
  public <T> T get(final Class<T> type) {
    return this.find(type).orElseThrow(() -> new IllegalStateException("No Bean found for type " + type.getName()));
  }

  /**
   * Returns every active bean assignable to the given type in registration
   * order, shadowing {@code @DefaultBean} entries whenever at least one active
   * non-default bean matches.
   *
   * @param type the requested bean type
   * @param <T>  the requested bean type
   * @return an immutable list of matching beans, possibly empty
   */
  public synchronized <T> List<T> all(final Class<T> type) {
    final State current = this.state;
    final List<ActiveMatch> active = this.matchingEntriesLocked(current, type);
    final List<T> matches = new ArrayList<>(active.size());
    for (final ActiveMatch match : active) {
      final Object effective = this.effectiveEntryLocked(current, match.name(), current.entries.get(match.name()));
      if (effective != null) {
        matches.add(type.cast(this.resolveLocked(current, match.name(), effective)));
      }
    }

    return List.copyOf(matches);
  }

  /**
   * Reports whether any active bean (default or non-default) assignable to
   * {@code type} exists in this pool, safely skipping entries whose conditions
   * are currently under evaluation.
   *
   * @param type the bean type to check
   * @return {@code true} if at least one active bean matches
   */
  public synchronized boolean hasActiveBean(final Class<?> type) {
    final State current = this.state;
    for (final String name : current.order) {
      if (current.evaluating.contains(name)) {
        continue;
      }
      final Object effective = this.effectiveEntryLocked(current, name, current.entries.get(name));
      if (effective != null && this.matches(type, effective)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Reports whether any active non-default bean assignable to {@code type}
   * exists in this pool, safely skipping entries whose conditions are currently
   * under evaluation.
   *
   * @param type the bean type to check
   * @return {@code true} if at least one active non-default bean matches
   */
  public synchronized boolean hasActiveNonDefaultBean(final Class<?> type) {
    final State current = this.state;
    for (final String name : current.order) {
      if (current.evaluating.contains(name)) {
        continue;
      }
      final Object effective = this.effectiveEntryLocked(current, name, current.entries.get(name));
      if (effective != null && this.matches(type, effective) && !this.isEffectiveDefault(current, name, effective)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Instantiates all remaining active lazy bean factories in registration order
   * and executes all registered {@link #onReady(Runnable)} callbacks.
   */
  public synchronized void ready() {
    final State current = this.state;
    current.byType.clear();
    for (final String name : List.copyOf(current.order)) {
      final Object raw = current.entries.get(name);
      if (raw instanceof Factory<?>) {
        final Object effective = this.effectiveEntryLocked(current, name, raw);
        if (effective instanceof Factory<?>) {
          this.resolveLocked(current, name, effective);
        }
      }
    }

    if (!current.readyHooks.isEmpty()) {
      final List<Runnable> hooks = List.copyOf(current.readyHooks);
      current.readyHooks.clear();
      for (final Runnable hook : hooks) {
        hook.run();
      }
    }
  }

  /**
   * Rebuilds this pool off-line by loading all {@link BeanRegistrar} services
   * from {@code classLoader}, invoking the optional {@code customizer}, and
   * executing {@link #ready()} on a staging pool before swapping the completed
   * state into place atomically.
   *
   * @param classLoader the class loader to discover registrars from
   * @param customizer  optional callback invoked after registrars are loaded
   *                    and before {@link #ready()}
   */
  public void reinitialize(final ClassLoader classLoader, final Consumer<BeanPool> customizer) {
    final BeanPool staging = new BeanPool(false);
    staging.loadRegistrars(classLoader);
    if (customizer != null) {
      customizer.accept(staging);
    }
    staging.ready();

    synchronized (this) {
      this.state = staging.state;
    }
  }

  /**
   * Captures a snapshot of the registered beans, factories, and ready hooks so
   * the pool can be rolled back if a subsequent reload fails.
   *
   * @return a point-in-time snapshot of this pool
   */
  public synchronized Snapshot snapshot() {
    final State current = this.state;
    final Map<String, Object> entriesCopy = new LinkedHashMap<>();
    for (final String name : current.order) {
      final Object entry = current.entries.get(name);
      if (entry != null) {
        entriesCopy.put(name, entry);
      }
    }
    return new Snapshot(
      entriesCopy,
      new LinkedHashSet<>(current.defaultNames),
      new ArrayList<>(current.readyHooks),
      new ArrayList<>(current.registeredBeans)
    );
  }

  /**
   * Restores this pool's entries and ready hooks from a previously captured
   * {@link Snapshot}, clearing any cached type lookups and in-flight state.
   *
   * @param snapshot the snapshot to restore
   */
  public synchronized void restore(final @NonNull Snapshot snapshot) {
    final State restored = new State();
    for (final Map.Entry<String, Object> entry : snapshot.entries.entrySet()) {
      restored.entries.put(entry.getKey(), entry.getValue());
      restored.order.add(entry.getKey());
    }
    restored.defaultNames.addAll(snapshot.defaultNames);
    restored.readyHooks.addAll(snapshot.readyHooks);
    restored.registeredBeans.addAll(snapshot.registeredBeans);
    this.state = restored;
  }

  /**
   * Creates a new isolated bean pool that does not share state with
   * {@link #instance()}.
   *
   * @return a fresh, empty bean pool
   */
  public static BeanPool create() {
    return new BeanPool(false);
  }

  /**
   * Creates a fresh inspection bean pool populated with all {@link BeanRegistrar}
   * services discovered via {@code classLoader} without calling
   * {@link #ready()} or instantiating any lazy bean factories.
   *
   * @param classLoader the class loader to discover registrars from
   * @return an inspected pool containing registered definitions
   */
  public static BeanPool inspect(final ClassLoader classLoader) {
    final BeanPool pool = new BeanPool(true);
    pool.loadRegistrars(classLoader);
    return pool;
  }

  /**
   * Invokes every {@link BeanRegistrar} discovered via {@code classLoader}
   * against this pool without instantiating lazy factories.
   *
   * @param classLoader the class loader to discover registrars from
   */
  public synchronized void loadRegistrars(final ClassLoader classLoader) {
    for (final BeanRegistrar registrar : ServiceLoader.load(BeanRegistrar.class, classLoader)) {
      final String previous = this.activeRegistrar;
      this.activeRegistrar = registrar.getClass().getName();
      try {
        registrar.register(this);
      } finally {
        this.activeRegistrar = previous;
      }
    }
  }

  /**
   * Returns every registration recorded via {@link #register(String, Class, Supplier)}
   * or {@link #registerIfAbsent(String, Class, Supplier)} in encounter order.
   *
   * @return immutable list of recorded bean registrations
   */
  public synchronized List<RegisteredBeanInfo> registeredBeans() {
    return List.copyOf(this.state.registeredBeans);
  }

  /**
   * Returns immutable definitions for every active registered bean without
   * instantiating lazy factories.
   *
   * @return immutable list of bean definitions in registration order
   */
  public synchronized List<BeanDefinition> definitions() {
    final State current = this.state;
    final List<BeanDefinition> result = new ArrayList<>(current.order.size());
    for (final String name : current.order) {
      final Object effective = this.effectiveEntryLocked(current, name, current.entries.get(name));
      if (effective != null) {
        result.add(this.toDefinition(name, effective));
      }
    }

    return List.copyOf(result);
  }

  /**
   * Returns the single active bean definition assignable to {@code type}
   * (shadowing default beans when non-default beans match) without
   * instantiating lazy factories.
   *
   * @param type the requested bean type
   * @return the unique matching definition, or empty when none matches
   * @throws IllegalStateException if more than one active bean matches
   */
  public synchronized Optional<BeanDefinition> findDefinition(final Class<?> type) {
    final State current = this.state;
    final List<ActiveMatch> matches = this.matchingEntriesLocked(current, type);
    if (matches.isEmpty()) {
      return Optional.empty();
    }
    if (matches.size() > 1) {
      throw this.ambiguous(current, type, matches.size());
    }
    final ActiveMatch match = matches.getFirst();
    return Optional.of(this.toDefinition(match.name(), match.entry()));
  }

  /**
   * Returns all active bean definitions assignable to {@code type} in
   * registration order (shadowing default beans when non-default beans match)
   * without instantiating lazy factories.
   *
   * @param type the requested bean type
   * @return immutable list of matching definitions
   */
  public synchronized List<BeanDefinition> allDefinitions(final Class<?> type) {
    final State current = this.state;
    final List<ActiveMatch> matches = this.matchingEntriesLocked(current, type);
    final List<BeanDefinition> result = new ArrayList<>(matches.size());
    for (final ActiveMatch match : matches) {
      result.add(this.toDefinition(match.name(), match.entry()));
    }

    return List.copyOf(result);
  }

  /**
   * Returns the number of currently registered {@link #onReady(Runnable)} hooks.
   *
   * @return the ready-hook count
   */
  public synchronized int readyHookCount() {
    return this.state.readyHooks.size();
  }

  private BeanDefinition toDefinition(final String name, final Object entry) {
    if (entry instanceof final Factory<?> factory) {
      return new BeanDefinition(name, factory.type(), false);
    }

    return new BeanDefinition(name, entry.getClass(), true);
  }

  /**
   * Clears the pool, loads all {@link BeanRegistrar} services discovered via
   * {@link ServiceLoader}, instantiates all lazy factories and runs all ready
   * hooks. If initialization fails, the previous pool state remains intact.
   */
  public static void initialize() {
    initialize(null);
  }

  /**
   * Reinitializes the singleton pool by loading all {@link BeanRegistrar}
   * services discovered via {@link ServiceLoader}, running the optional
   * {@code customizer} before lazy instantiation, then instantiating all lazy
   * factories and running all ready hooks.
   *
   * @param customizer optional callback invoked after registrars are loaded and
   *                   before {@link #ready()}
   */
  public static void initialize(final Consumer<BeanPool> customizer) {
    INSTANCE.reinitialize(Thread.currentThread().getContextClassLoader(), customizer);
  }

  /**
   * Returns the process-wide pool instance.
   *
   * @return the singleton pool
   */
  public static BeanPool instance() {
    return INSTANCE;
  }

  private List<ActiveMatch> matchingEntriesLocked(final State current, final Class<?> type) {
    final List<ActiveMatch> primary = new ArrayList<>();
    final List<ActiveMatch> defaults = new ArrayList<>();
    for (final String name : current.order) {
      final Object effective = this.effectiveEntryLocked(current, name, current.entries.get(name));
      if (effective == null || !this.matches(type, effective)) {
        continue;
      }
      if (this.isEffectiveDefault(current, name, effective)) {
        defaults.add(new ActiveMatch(name, effective));
      } else {
        primary.add(new ActiveMatch(name, effective));
      }
    }
    return primary.isEmpty() ? defaults : primary;
  }

  private Object effectiveEntryLocked(final State current, final String name, final Object entry) {
    if (entry == null) {
      return null;
    }
    if (!(entry instanceof final Factory<?> factory)) {
      return entry;
    }
    if (factory.condition() == null) {
      return factory;
    }
    if (this.inspection) {
      return factory;
    }
    if (!current.evaluating.add(name)) {
      return null;
    }
    final boolean active;
    try {
      active = factory.condition().test(this);
    } finally {
      current.evaluating.remove(name);
    }
    if (active) {
      return factory;
    }
    return factory.fallback() != null ? this.effectiveEntryLocked(current, name, factory.fallback()) : null;
  }

  private boolean isRawDefault(final State current, final String name, final Object entry) {
    if (entry instanceof final Factory<?> factory) {
      return factory.defaultBean();
    }
    return current.defaultNames.contains(name);
  }

  private boolean isEffectiveDefault(final State current, final String name, final Object effective) {
    if (effective instanceof final Factory<?> factory) {
      return factory.defaultBean();
    }
    return current.defaultNames.contains(name);
  }

  private Object resolveLocked(final State current, final String name, final Object entry) {
    if (!(entry instanceof final Factory<?> factory)) {
      return entry;
    }

    if (!current.creating.add(name)) {
      throw new IllegalStateException("Circular bean dependency: " + this.cyclePath(current, name));
    }

    try {
      final Object instance = factory.supplier().get();
      if (instance == null) {
        throw new IllegalStateException("Bean factory '" + name + "' returned null");
      }
      current.entries.put(name, instance);
      if (factory.defaultBean()) {
        current.defaultNames.add(name);
      } else {
        current.defaultNames.remove(name);
      }
      current.byType.clear();
      return instance;
    } finally {
      current.creating.remove(name);
    }
  }

  private String cyclePath(final State current, final String repeated) {
    final StringBuilder path = new StringBuilder();
    boolean started = false;
    for (final String name : current.creating) {
      if (name.equals(repeated)) {
        started = true;
      }
      if (started) {
        path.append(name).append(" -> ");
      }
    }

    return path.append(repeated).toString();
  }

  private boolean matches(final Class<?> type, final Object entry) {
    if (entry instanceof final Factory<?> factory) {
      return type.isAssignableFrom(factory.type());
    }

    return type.isInstance(entry);
  }

  private Class<?> typeOf(final Object entry) {
    if (entry instanceof final Factory<?> factory) {
      return factory.type();
    }

    return entry.getClass();
  }

  private String typeNameOf(final Object entry) {
    return this.typeOf(entry).getName();
  }

  private IllegalStateException ambiguous(final State current, final Class<?> type) {
    final int count;
    synchronized (this) {
      count = this.matchingEntriesLocked(current, type).size();
    }
    return this.ambiguous(current, type, count);
  }

  private IllegalStateException ambiguous(final State current, final Class<?> type, final int count) {
    return new IllegalStateException("Expected a single bean of type '"
      + type.getName() + "' but found " + count + " beans");
  }

  /**
   * Metadata recorded for each bean registration made via
   * {@link #register(String, Class, Supplier)},
   * {@link #registerDefault(String, Class, Supplier)},
   * {@link #registerConditional(String, Class, boolean, Predicate, Supplier)},
   * or {@link #registerIfAbsent(String, Class, Supplier)}.
   *
   * @param name        registered bean name
   * @param type        declared bean class
   * @param registrar   fully qualified {@link BeanRegistrar} class name, or {@code null} for programmatic registrations
   * @param synthetic   {@code true} when registered via {@link #registerIfAbsent(String, Class, Supplier)}
   * @param defaultBean {@code true} when registered as a fallback {@link io.iridium4j.core.component.DefaultBean}
   */
  public record RegisteredBeanInfo(String name, Class<?> type, String registrar, boolean synthetic, boolean defaultBean) {

    /**
     * Creates a non-default registration record.
     *
     * @param name      registered bean name
     * @param type      declared bean class
     * @param registrar fully qualified {@link BeanRegistrar} class name, or {@code null}
     * @param synthetic {@code true} when registered via {@link #registerIfAbsent(String, Class, Supplier)}
     */
    public RegisteredBeanInfo(final String name, final Class<?> type, final String registrar, final boolean synthetic) {
      this(name, type, registrar, synthetic, false);
    }
  }

  /**
   * Opaque snapshot of a {@link BeanPool}'s entries, ready hooks, and
   * recorded registrations.
   */
  public static final class Snapshot {
    private final Map<String, Object> entries;
    private final Set<String> defaultNames;
    private final List<Runnable> readyHooks;
    private final List<RegisteredBeanInfo> registeredBeans;

    private Snapshot(
      final Map<String, Object> entries,
      final Set<String> defaultNames,
      final List<Runnable> readyHooks,
      final List<RegisteredBeanInfo> registeredBeans
    ) {
      this.entries = entries;
      this.defaultNames = defaultNames;
      this.readyHooks = readyHooks;
      this.registeredBeans = registeredBeans;
    }
  }

  private static final class State {
    private final ConcurrentHashMap<String, Object> entries = new ConcurrentHashMap<>();
    private final Set<String> defaultNames = new LinkedHashSet<>();
    private final Set<String> order = new LinkedHashSet<>();
    private final ConcurrentHashMap<Class<?>, Object> byType = new ConcurrentHashMap<>();
    private final Set<String> creating = new LinkedHashSet<>();
    private final Set<String> evaluating = new LinkedHashSet<>();
    private final List<Runnable> readyHooks = new ArrayList<>();
    private final List<RegisteredBeanInfo> registeredBeans = new ArrayList<>();
  }

  private record ActiveMatch(String name, Object entry) {
  }

  private record Factory<T>(
    Class<T> type,
    Supplier<? extends T> supplier,
    boolean defaultBean,
    Predicate<BeanPool> condition,
    Factory<?> fallback
  ) {
    private Factory<T> withFallback(final Factory<?> nextFallback) {
      return new Factory<>(this.type, this.supplier, this.defaultBean, this.condition, nextFallback);
    }
  }
}
