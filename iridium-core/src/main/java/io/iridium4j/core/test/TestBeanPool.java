package io.iridium4j.core.test;

import io.iridium4j.core.bean.BeanPool;

import java.util.function.Consumer;

/**
 * Scoped {@link BeanPool} helper for unit tests.
 *
 * <p>Use {@link #fresh()} for a completely isolated pool that never touches
 * {@link BeanPool#instance()}, or {@link #isolated()} /
 * {@link #initialized(Consumer)} when testing code that reads from the static
 * singleton pool.
 */
public final class TestBeanPool implements AutoCloseable {

  private final BeanPool.Snapshot previous;
  private final BeanPool pool;
  private boolean closed;

  private TestBeanPool(final BeanPool.Snapshot previous, final BeanPool pool) {
    this.previous = previous;
    this.pool = pool;
  }

  /**
   * Creates a completely isolated {@link BeanPool} without modifying
   * {@link BeanPool#instance()}. The pool is cleared on {@link #close()}.
   *
   * @return an {@link AutoCloseable} isolated bean pool holder
   */
  public static TestBeanPool fresh() {
    return new TestBeanPool(null, BeanPool.create());
  }

  /**
   * Snapshots and clears {@link BeanPool#instance()}, restoring the previous
   * state when closed.
   *
   * @return an {@link AutoCloseable} scope guard
   */
  public static TestBeanPool isolated() {
    final BeanPool instance = BeanPool.instance();
    final BeanPool.Snapshot snapshot = instance.snapshot();
    instance.clear();
    return new TestBeanPool(snapshot, instance);
  }

  /**
   * Snapshots {@link BeanPool#instance()}, initializes it with the optional
   * {@code customizer} before {@link BeanPool#ready()}, and restores the
   * previous state when closed.
   *
   * @param customizer optional pre-ready bean customizer
   * @return an {@link AutoCloseable} scope guard
   */
  public static TestBeanPool initialized(final Consumer<BeanPool> customizer) {
    final BeanPool instance = BeanPool.instance();
    final BeanPool.Snapshot snapshot = instance.snapshot();
    BeanPool.initialize(customizer);
    return new TestBeanPool(snapshot, instance);
  }

  /**
   * Returns the managed {@link BeanPool}.
   *
   * @return the bean pool
   */
  public BeanPool pool() {
    return this.pool;
  }

  @Override
  public void close() {
    if (!this.closed) {
      this.closed = true;
      if (this.previous != null) {
        this.pool.restore(this.previous);
      } else {
        this.pool.clear();
      }
    }
  }
}
