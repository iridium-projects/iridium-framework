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
import java.util.function.Supplier;

/**
 * Central registry of managed beans, keyed by name and resolved by type.
 *
 * <p>The pool is a process-wide singleton (with isolated instances available
 * via {@link #create()}). Beans may be registered eagerly via
 * {@link #put(String, Object)} or lazily via
 * {@link #register(String, Class, Supplier)}. Lazy factories are instantiated
 * on demand so cross-module registration order does not matter, and circular
 * dependencies are detected and reported.
 *
 * <p>Runtime lookups for already-instantiated beans ({@link #get(String)}) and
 * cached type lookups ({@link #find(Class)}) are lock-free. Reloading via
 * {@link #reinitialize(ClassLoader, Consumer)} stages the next state off-line
 * and publishes it atomically.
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
   * <p>The factory is invoked at most once, either when the bean is first
   * requested or when {@link #ready()} runs during {@link #initialize()}.
   * Duplicate bean names are rejected unless this pool was opened for
   * inspection via {@link #inspect(ClassLoader)}.
   *
   * @param name    the bean name
   * @param type    the declared bean type used for type-based lookups before
   *                instantiation
   * @param factory the supplier that creates the bean instance
   * @param <T>     the bean type
   * @throws IllegalStateException if a bean is already registered under {@code name}
   */
  public synchronized <T> void register(
    final String name,
    final Class<T> type,
    final Supplier<? extends T> factory
  ) {
    Objects.requireNonNull(name, "name must not be null");
    Objects.requireNonNull(type, "type must not be null");
    Objects.requireNonNull(factory, "factory must not be null");

    final State current = this.state;
    current.registeredBeans.add(new RegisteredBeanInfo(name, type, this.activeRegistrar, false));

    final Object existing = current.entries.get(name);
    if (existing != null && !this.inspection) {
      throw new IllegalStateException(
        "Duplicate bean name '" + name + "': cannot register '" + type.getName()
          + "' because '" + this.typeNameOf(existing) + "' is already registered"
      );
    }

    current.entries.put(name, new Factory<>(type, factory));
    current.order.add(name);
    current.byType.clear();
  }

  /**
   * Registers a synthetic lazy bean factory under {@code name} when absent.
   *
   * <p>If a bean with the exact same {@link Class} is already registered under
   * {@code name}, this call is a no-op. If a different {@link Class} is already
   * registered under {@code name} (and this pool is not in inspection mode), an
   * {@link IllegalStateException} is thrown.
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
      current.entries.put(name, new Factory<>(type, factory));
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
   * if needed.
   *
   * @param name the bean name
   * @param <T>  the expected bean type
   * @return the bean, or {@code null} when no bean has that name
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
      final Object lockedEntry = locked.entries.get(name);
      if (lockedEntry == null) {
        return null;
      }
      return (T) this.resolveLocked(locked, name, lockedEntry);
    }
  }

  /**
   * Returns the single bean assignable to the given type, or empty if none is
   * registered.
   *
   * @param type the requested bean type
   * @param <T>  the requested bean type
   * @return the unique matching bean, or {@link Optional#empty()} when none
   * matches
   * @throws IllegalStateException if more than one bean matches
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

      String matchName = null;
      Object matchEntry = null;
      int count = 0;
      for (final String name : locked.order) {
        final Object entry = locked.entries.get(name);
        if (entry != null && this.matches(type, entry)) {
          count++;
          matchName = name;
          matchEntry = entry;
        }
      }

      if (count == 0) {
        return Optional.empty();
      }
      if (count > 1) {
        locked.byType.put(type, AMBIGUOUS);
        throw this.ambiguous(locked, type);
      }

      final Object resolved = this.resolveLocked(locked, matchName, matchEntry);
      locked.byType.put(type, resolved);
      return Optional.of(type.cast(resolved));
    }
  }

  /**
   * Returns the single bean assignable to the given type.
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
   * Returns every bean assignable to the given type, in registration order.
   *
   * @param type the requested bean type
   * @param <T>  the requested bean type
   * @return an immutable list of matching beans, possibly empty
   */
  public synchronized <T> List<T> all(final Class<T> type) {
    final State current = this.state;
    final List<String> names = new ArrayList<>();
    for (final String name : current.order) {
      final Object entry = current.entries.get(name);
      if (entry != null && this.matches(type, entry)) {
        names.add(name);
      }
    }

    final List<T> matches = new ArrayList<>(names.size());
    for (final String name : names) {
      matches.add(type.cast(this.resolveLocked(current, name, current.entries.get(name))));
    }

    return List.copyOf(matches);
  }

  /**
   * Instantiates all remaining lazy bean factories in registration order and
   * executes all registered {@link #onReady(Runnable)} callbacks.
   */
  public synchronized void ready() {
    final State current = this.state;
    for (final String name : List.copyOf(current.order)) {
      final Object entry = current.entries.get(name);
      if (entry instanceof Factory<?>) {
        this.resolveLocked(current, name, entry);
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
   * <p>If any step fails, this pool's previous state remains untouched.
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
   * <p>Inspection mode records every registration in {@link #registeredBeans()}
   * without throwing on duplicate bean names so validation tooling can report
   * all collisions at once.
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
   * Returns immutable definitions for every registered bean without
   * instantiating lazy factories.
   *
   * @return immutable list of bean definitions in registration order
   */
  public synchronized List<BeanDefinition> definitions() {
    final State current = this.state;
    final List<BeanDefinition> result = new ArrayList<>(current.order.size());
    for (final String name : current.order) {
      final Object entry = current.entries.get(name);
      if (entry != null) {
        result.add(this.toDefinition(name, entry));
      }
    }

    return List.copyOf(result);
  }

  /**
   * Returns the single bean definition assignable to {@code type} without
   * instantiating lazy factories.
   *
   * @param type the requested bean type
   * @return the unique matching definition, or empty when none matches
   * @throws IllegalStateException if more than one bean matches
   */
  public synchronized Optional<BeanDefinition> findDefinition(final Class<?> type) {
    final State current = this.state;
    BeanDefinition match = null;
    for (final String name : current.order) {
      final Object entry = current.entries.get(name);
      if (entry == null || !this.matches(type, entry)) {
        continue;
      }

      if (match != null) {
        throw this.ambiguous(current, type);
      }

      match = this.toDefinition(name, entry);
    }

    return Optional.ofNullable(match);
  }

  /**
   * Returns all bean definitions assignable to {@code type} in registration
   * order without instantiating lazy factories.
   *
   * @param type the requested bean type
   * @return immutable list of matching definitions
   */
  public synchronized List<BeanDefinition> allDefinitions(final Class<?> type) {
    final State current = this.state;
    final List<BeanDefinition> result = new ArrayList<>();
    for (final String name : current.order) {
      final Object entry = current.entries.get(name);
      if (entry != null && this.matches(type, entry)) {
        result.add(this.toDefinition(name, entry));
      }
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
   * factories and running all ready hooks. The new state is published
   * atomically; if initialization fails, the previous pool state remains intact.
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
    int count = 0;
    for (final Object entry : current.entries.values()) {
      if (this.matches(type, entry)) {
        count++;
      }
    }

    return new IllegalStateException("Expected a single bean of type '"
      + type.getName() + "' but found " + count + " beans");
  }

  /**
   * Metadata recorded for each bean registration made via
   * {@link #register(String, Class, Supplier)} or
   * {@link #registerIfAbsent(String, Class, Supplier)}.
   *
   * @param name      registered bean name
   * @param type      declared bean class
   * @param registrar fully qualified {@link BeanRegistrar} class name, or {@code null} for programmatic registrations
   * @param synthetic {@code true} when registered via {@link #registerIfAbsent(String, Class, Supplier)}
   */
  public record RegisteredBeanInfo(String name, Class<?> type, String registrar, boolean synthetic) {
  }

  /**
   * Opaque snapshot of a {@link BeanPool}'s entries, ready hooks, and
   * recorded registrations.
   */
  public static final class Snapshot {
    private final Map<String, Object> entries;
    private final List<Runnable> readyHooks;
    private final List<RegisteredBeanInfo> registeredBeans;

    private Snapshot(
      final Map<String, Object> entries,
      final List<Runnable> readyHooks,
      final List<RegisteredBeanInfo> registeredBeans
    ) {
      this.entries = entries;
      this.readyHooks = readyHooks;
      this.registeredBeans = registeredBeans;
    }
  }

  private static final class State {
    private final ConcurrentHashMap<String, Object> entries = new ConcurrentHashMap<>();
    private final Set<String> order = new LinkedHashSet<>();
    private final ConcurrentHashMap<Class<?>, Object> byType = new ConcurrentHashMap<>();
    private final Set<String> creating = new LinkedHashSet<>();
    private final List<Runnable> readyHooks = new ArrayList<>();
    private final List<RegisteredBeanInfo> registeredBeans = new ArrayList<>();
  }

  private record Factory<T>(Class<T> type, Supplier<? extends T> supplier) {
  }
}
