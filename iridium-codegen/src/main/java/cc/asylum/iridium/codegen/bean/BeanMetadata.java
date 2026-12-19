package cc.asylum.iridium.codegen.bean;

import java.util.ArrayList;
import java.util.List;

/**
 * Accumulates compile-time bean graph specifications across annotation-processing
 * rounds.
 */
public final class BeanMetadata {

  private final List<BeanSpec> beans = new ArrayList<>();
  private final List<ReadyHookSpec> readyHooks = new ArrayList<>();

  /**
   * Records a bean specification.
   *
   * @param spec the bean specification
   */
  public void addBean(final BeanSpec spec) {
    beans.add(spec);
  }

  /**
   * Records an {@code onReady} hook specification.
   *
   * @param spec the ready-hook specification
   */
  public void addReadyHook(final ReadyHookSpec spec) {
    readyHooks.add(spec);
  }

  /**
   * Returns all recorded bean specifications in registration order.
   *
   * @return immutable list of bean specifications
   */
  public List<BeanSpec> beans() {
    return List.copyOf(beans);
  }

  /**
   * Returns all recorded {@code onReady} hook specifications in registration order.
   *
   * @return immutable list of ready-hook specifications
   */
  public List<ReadyHookSpec> readyHooks() {
    return List.copyOf(readyHooks);
  }

  /**
   * Reports whether no beans or ready hooks have been recorded.
   *
   * @return {@code true} when empty
   */
  public boolean empty() {
    return beans.isEmpty() && readyHooks.isEmpty();
  }
}
