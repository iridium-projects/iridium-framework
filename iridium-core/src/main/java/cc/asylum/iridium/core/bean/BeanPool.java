package cc.asylum.iridium.core.bean;

import cc.asylum.iridium.core.annotation.Internal;

import java.util.*;

/**
 * Central registry of managed beans, keyed by name and resolved by type.
 *
 * <p>The pool is a process-wide singleton. Beans are stored in registration
 * order; type lookups return a unique match or throw when no bean or more than
 * one bean matches. Type resolutions are cached until the pool changes.
 */
@Internal
public final class BeanPool {
  private static final BeanPool INSTANCE = new BeanPool();

  private final Map<String, Object> beans = new LinkedHashMap<>();
  private final Map<Class<?>, Object> byType = new IdentityHashMap<>();

  private BeanPool() {
  }

  /**
   * Registers a bean under the given name, replacing any existing entry.
   *
   * @param name the bean name
   * @param bean the bean instance
   */
  public void put(final String name, final Object bean) {
    beans.put(name, bean);
    byType.clear();
  }

  /**
   * Removes every registered bean and clears the type-resolution cache.
   */
  public void clear() {
    beans.clear();
    byType.clear();
  }

  /**
   * Returns the bean registered under the given name.
   *
   * @param name the bean name
   * @param <T> the expected bean type
   * @return the bean, or {@code null} when no bean has that name
   */
  @SuppressWarnings("unchecked")
  public <T> T get(final String name) {
    return (T) beans.get(name);
  }

  /**
   * Returns the single bean assignable to the given type.
   *
   * @param type the requested bean type
   * @param <T> the requested bean type
   * @return the unique matching bean
   * @throws IllegalStateException if no bean or more than one bean matches
   */
  public <T> T get(final Class<T> type) {
    final Object cached = byType.get(type);
    if (cached != null) {
      if (cached == AMBIGUOUS) {
        throw ambiguous(type);
      }
      return type.cast(cached);
    }

    Object match = null;
    int count = 0;
    for (final Object bean : beans.values()) {
      if (type.isInstance(bean)) {
        count++;
        match = bean;
      }
    }

    if (count == 0) {
      throw new IllegalStateException("No Bean found for type " + type.getName());
    }
    if (count > 1) {
      byType.put(type, AMBIGUOUS);
      throw ambiguous(type);
    }

    byType.put(type, match);
    return type.cast(match);
  }

  /**
   * Returns every bean assignable to the given type, in registration order.
   *
   * @param type the requested bean type
   * @param <T> the requested bean type
   * @return an immutable list of matching beans, possibly empty
   */
  public <T> List<T> all(final Class<T> type) {
    final List<T> matches = new ArrayList<>();
    for (final Object bean : beans.values()) {
      if (type.isInstance(bean)) {
        matches.add(type.cast(bean));
      }
    }

    return List.copyOf(matches);
  }

  /**
   * Clears the pool and repopulates it from all {@link BeanRegistrar} services
   * discovered via {@link ServiceLoader}.
   */
  public static void initialize() {
    INSTANCE.clear();

    for (final BeanRegistrar registrar : ServiceLoader.load(BeanRegistrar.class)) {
      registrar.register(INSTANCE);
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

  private static IllegalStateException ambiguous(final Class<?> type) {
    int count = 0;
    for (final Object bean : INSTANCE.beans.values()) {
      if (type.isInstance(bean)) {
        count++;
      }
    }
    return new IllegalStateException("Expected a single bean of type '"
      + type.getName() + "' but found " + count + " beans");
  }

  private static final Object AMBIGUOUS = new Object();
}
