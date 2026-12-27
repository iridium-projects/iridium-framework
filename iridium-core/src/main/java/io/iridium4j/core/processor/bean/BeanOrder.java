package io.iridium4j.core.processor.bean;

import io.iridium4j.codegen.bean.ConstructorResolver;
import io.iridium4j.core.util.ListUtils;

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

  private static final InjectConstructorResolver CONSTRUCTORS = new InjectConstructorResolver();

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
    final ExecutableElement constructor = switch (CONSTRUCTORS.resolve(component).orElse(null)) {
      case ConstructorResolver.Resolution.Resolved(final ExecutableElement resolved) -> resolved;
      case null, default -> null;
    };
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
