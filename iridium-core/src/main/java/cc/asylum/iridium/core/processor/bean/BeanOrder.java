package cc.asylum.iridium.core.processor.bean;

import cc.asylum.iridium.codegen.model.Elements;
import cc.asylum.iridium.core.util.ListUtils;

import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import java.util.*;

/**
 * Orders component types so that constructor dependencies are registered first.
 *
 * <p>Dependencies are inferred from constructor parameter types that match other
 * known components. Cycles, if present, are appended in encounter order.
 */
final class BeanOrder {

  private BeanOrder() {
  }

  /**
   * Sorts the given components in dependency order.
   *
   * @param components the component types to order
   * @return a new list with dependencies placed before their dependents
   */
  static List<TypeElement> sort(final Set<TypeElement> components) {
    final Map<TypeElement, Set<TypeElement>> deps = new IdentityHashMap<>();
    for (final TypeElement component : components) {
      deps.put(component, dependencies(component, components));
    }

    return ListUtils.topologicalSort(components, deps);
  }

  private static Set<TypeElement> dependencies(final TypeElement component, final Set<TypeElement> components) {
    final Set<TypeElement> deps = Collections.newSetFromMap(new IdentityHashMap<>());
    final ExecutableElement constructor = Elements.constructor(component);
    if (constructor == null) {
      return deps;
    }

    for (final VariableElement parameter : constructor.getParameters()) {
      for (final TypeElement candidate : components) {
        if (candidate != component && candidate.asType().equals(parameter.asType())) {
          deps.add(candidate);
        }
      }
    }

    return deps;
  }
}
