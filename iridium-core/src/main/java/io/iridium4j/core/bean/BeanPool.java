package io.iridium4j.core.bean;

import io.iridium4j.core.annotation.Internal;
import io.iridium4j.core.component.Component;
import lombok.NonNull;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Central registry of managed beans, keyed by name and resolved by type.
 *
 * <p>The pool is a process-wide singleton. Beans may be registered eagerly via
 * {@link #put(String, Object)} or lazily via
 * {@link #register(String, Class, Supplier)}. Lazy factories are instantiated
 * on demand so cross-module registration order does not matter, and circular
 * dependencies are detected and reported.
 */
@Internal
@Component
public final class BeanPool {
  private static final BeanPool INSTANCE = new BeanPool();
  private static final Object AMBIGUOUS = new Object();

  private final Map<String, Object> entries = new LinkedHashMap<>();
  private final Map<Class<?>, Object> byType = new IdentityHashMap<>();
  private final Set<String> creating = new LinkedHashSet<>();
  private final List<Runnable> readyHooks = new ArrayList<>();

  private BeanPool() {
  }

  /**
   * Registers a bean instance under the given name, replacing any existing entry.
   *
   * @param name the bean name
   * @param bean the bean instance
   */
  public void put(final String name, final Object bean) {
    this.entries.put(name, bean);
    this.byType.clear();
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
  public <T> void replace(
    final @NonNull Class<T> type,
    final @NonNull T replacement
  ) {
    final String targetName = this.removeMatching(type);
    final String name = targetName != null ? targetName : this.defaultBeanName(type);
    this.entries.put(name, replacement);
    this.byType.clear();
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
  public <T> void replace(
    final @NonNull Class<T> type,
    final @NonNull String name,
    final @NonNull T replacement
  ) {
    this.removeMatching(type);
    this.entries.put(name, replacement);
    this.byType.clear();
  }

  private String removeMatching(final Class<?> type) {
    String firstRemoved = null;
    final var iterator = this.entries.entrySet().iterator();
    while (iterator.hasNext()) {
      final var entry = iterator.next();
      if (this.matches(type, entry.getValue())) {
        if (firstRemoved == null) {
          firstRemoved = entry.getKey();
        }
        iterator.remove();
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
   * Registers a lazy bean factory under the given name, replacing any existing
   * entry.
   *
   * <p>The factory is invoked at most once, either when the bean is first
   * requested or when {@link #ready()} runs during {@link #initialize()}.
   *
   * @param name    the bean name
   * @param type    the declared bean type used for type-based lookups before
   *                instantiation
   * @param factory the supplier that creates the bean instance
   * @param <T>     the bean type
   */
  public <T> void register(
    final String name,
    final Class<T> type,
    final Supplier<? extends T> factory
  ) {
    entries.put(name, new Factory<>(type, factory));
    byType.clear();
  }

  /**
   * Registers a callback to run once all beans in the pool have been
   * instantiated during {@link #initialize()} or {@link #ready()}.
   *
   * @param action the callback to execute
   */
  public void onReady(final Runnable action) {
    readyHooks.add(action);
  }

  /**
   * Removes every registered bean, factory, hook and cached type lookup.
   */
  public void clear() {
    entries.clear();
    byType.clear();
    creating.clear();
    readyHooks.clear();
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
    final Object entry = entries.get(name);
    if (entry == null) {
      return null;
    }
    return (T) resolve(name, entry);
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
    final Object cached = byType.get(type);
    if (cached != null) {
      if (cached == AMBIGUOUS) {
        throw this.ambiguous(type);
      }
      return Optional.of(type.cast(cached));
    }

    String matchName = null;
    Object matchEntry = null;
    int count = 0;
    for (final Map.Entry<String, Object> entry : entries.entrySet()) {
      if (this.matches(type, entry.getValue())) {
        count++;
        matchName = entry.getKey();
        matchEntry = entry.getValue();
      }
    }

    if (count == 0) {
      return Optional.empty();
    }
    if (count > 1) {
      byType.put(type, AMBIGUOUS);
      throw this.ambiguous(type);
    }

    final Object resolved = resolve(matchName, matchEntry);
    byType.put(type, resolved);
    return Optional.of(type.cast(resolved));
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
  public <T> List<T> all(final Class<T> type) {
    final List<String> names = new ArrayList<>();
    for (final Map.Entry<String, Object> entry : entries.entrySet()) {
      if (matches(type, entry.getValue())) {
        names.add(entry.getKey());
      }
    }

    final List<T> matches = new ArrayList<>(names.size());
    for (final String name : names) {
      matches.add(type.cast(resolve(name, entries.get(name))));
    }

    return List.copyOf(matches);
  }

  /**
   * Instantiates all remaining lazy bean factories in registration order and
   * executes all registered {@link #onReady(Runnable)} callbacks.
   */
  public void ready() {
    for (final String name : List.copyOf(entries.keySet())) {
      final Object entry = entries.get(name);
      if (entry instanceof Factory<?>) {
        resolve(name, entry);
      }
    }

    if (!readyHooks.isEmpty()) {
      final List<Runnable> hooks = List.copyOf(readyHooks);
      readyHooks.clear();
      for (final Runnable hook : hooks) {
        hook.run();
      }
    }
  }

  /**
   * Captures a snapshot of the registered beans, factories, and ready hooks so
   * the pool can be rolled back if a subsequent reload fails.
   *
   * @return a point-in-time snapshot of this pool
   */
  public Snapshot snapshot() {
    return new Snapshot(new LinkedHashMap<>(entries), new ArrayList<>(readyHooks));
  }

  /**
   * Restores this pool's entries and ready hooks from a previously captured
   * {@link Snapshot}, clearing any cached type lookups and in-flight state.
   *
   * @param snapshot the snapshot to restore
   */
  public void restore(final @NonNull Snapshot snapshot) {
    entries.clear();
    byType.clear();
    creating.clear();
    readyHooks.clear();
    entries.putAll(snapshot.entries);
    readyHooks.addAll(snapshot.readyHooks);
  }

  /**
   * Creates a new isolated bean pool that does not share state with
   * {@link #instance()}.
   *
   * @return a fresh, empty bean pool
   */
  public static BeanPool create() {
    return new BeanPool();
  }

  /**
   * Creates a fresh bean pool populated with all {@link BeanRegistrar}
   * services discovered via {@code classLoader} without calling
   * {@link #ready()} or instantiating any lazy bean factories.
   *
   * @param classLoader the class loader to discover registrars from
   * @return an inspected pool containing registered definitions
   */
  public static BeanPool inspect(final ClassLoader classLoader) {
    final BeanPool pool = create();
    pool.loadRegistrars(classLoader);
    return pool;
  }

  /**
   * Invokes every {@link BeanRegistrar} discovered via {@code classLoader}
   * against this pool without instantiating lazy factories.
   *
   * @param classLoader the class loader to discover registrars from
   */
  public void loadRegistrars(final ClassLoader classLoader) {
    for (final BeanRegistrar registrar : ServiceLoader.load(BeanRegistrar.class, classLoader)) {
      registrar.register(this);
    }
  }

  /**
   * Returns immutable definitions for every registered bean without
   * instantiating lazy factories.
   *
   * @return immutable list of bean definitions in registration order
   */
  public List<BeanDefinition> definitions() {
    final List<BeanDefinition> result = new ArrayList<>(entries.size());
    for (final Map.Entry<String, Object> entry : entries.entrySet()) {
      result.add(toDefinition(entry.getKey(), entry.getValue()));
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
  public Optional<BeanDefinition> findDefinition(final Class<?> type) {
    BeanDefinition match = null;
    for (final Map.Entry<String, Object> entry : entries.entrySet()) {
      if (!this.matches(type, entry.getValue())) {
        continue;
      }

      if (match != null) {
        throw this.ambiguous(type);
      }

      match = this.toDefinition(entry.getKey(), entry.getValue());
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
  public List<BeanDefinition> allDefinitions(final Class<?> type) {
    final List<BeanDefinition> result = new ArrayList<>();
    for (final Map.Entry<String, Object> entry : entries.entrySet()) {
      if (this.matches(type, entry.getValue())) {
        result.add(toDefinition(entry.getKey(), entry.getValue()));
      }
    }

    return List.copyOf(result);
  }

  /**
   * Returns the number of currently registered {@link #onReady(Runnable)} hooks.
   *
   * @return the ready-hook count
   */
  public int readyHookCount() {
    return readyHooks.size();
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
   * hooks. If initialization fails, the previous pool state is restored.
   */
  public static void initialize() {
    initialize(null);
  }

  /**
   * Clears the pool, loads all {@link BeanRegistrar} services discovered via
   * {@link ServiceLoader}, runs the optional {@code customizer} before lazy
   * instantiation, then instantiates all lazy factories and runs all ready
   * hooks. If initialization fails, the previous pool state is restored.
   *
   * @param customizer optional callback invoked after registrars are loaded and
   *                   before {@link #ready()}
   */
  public static void initialize(final Consumer<BeanPool> customizer) {
    final Snapshot previous = INSTANCE.snapshot();
    try {
      INSTANCE.clear();
      INSTANCE.loadRegistrars(Thread.currentThread().getContextClassLoader());
      if (customizer != null) {
        customizer.accept(INSTANCE);
      }
      INSTANCE.ready();
    } catch (final RuntimeException | Error failure) {
      INSTANCE.restore(previous);
      throw failure;
    }
  }

  /**
   * Returns the process-wide pool instance.
   *
   * @return the singleton pool
   */
  public static BeanPool instance() {
    return INSTANCE;
  }

  private Object resolve(final String name, final Object entry) {
    if (!(entry instanceof final Factory<?> factory)) {
      return entry;
    }

    if (!creating.add(name)) {
      throw new IllegalStateException("Circular bean dependency: " + cyclePath(name));
    }

    try {
      final Object instance = factory.supplier().get();
      if (instance == null) {
        throw new IllegalStateException("Bean factory '" + name + "' returned null");
      }
      entries.put(name, instance);
      byType.clear();
      return instance;
    } finally {
      creating.remove(name);
    }
  }

  private String cyclePath(final String repeated) {
    final StringBuilder path = new StringBuilder();
    boolean started = false;
    for (final String name : creating) {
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

  private IllegalStateException ambiguous(final Class<?> type) {
    int count = 0;
    for (final Object entry : entries.values()) {
      if (matches(type, entry)) {
        count++;
      }
    }

    return new IllegalStateException("Expected a single bean of type '"
      + type.getName() + "' but found " + count + " beans");
  }

  /**
   * Opaque snapshot of a {@link BeanPool}'s entries and ready hooks.
   */
  public static final class Snapshot {
    private final Map<String, Object> entries;
    private final List<Runnable> readyHooks;

    private Snapshot(final Map<String, Object> entries, final List<Runnable> readyHooks) {
      this.entries = entries;
      this.readyHooks = readyHooks;
    }
  }

  private record Factory<T>(Class<T> type, Supplier<? extends T> supplier) {
  }
}
