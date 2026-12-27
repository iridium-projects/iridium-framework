package io.iridium4j.codegen.bean;

import java.util.List;

/**
 * Compile-time specification of an {@code onReady} hook and its referenced beans.
 *
 * @param dependencies pool dependencies referenced by the hook
 */
public record ReadyHookSpec(List<BeanDependencySpec> dependencies) {

  /**
   * Normalizes the dependency list into an immutable copy.
   */
  public ReadyHookSpec {
    dependencies = List.copyOf(dependencies);
  }
}
