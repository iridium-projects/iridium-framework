package cc.asylum.iridium.codegen.bean;

import java.util.List;

/**
 * Compile-time specification of an {@code onReady} hook and its referenced beans.
 *
 * @param dependencies pool dependencies referenced by the hook
 */
public record ReadyHookSpec(List<BeanDependencySpec> dependencies) {
  public ReadyHookSpec {
    dependencies = List.copyOf(dependencies);
  }
}
