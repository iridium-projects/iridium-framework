package io.iridium4j.core.processor.bean;

import io.iridium4j.codegen.ServiceProvider;
import io.iridium4j.codegen.bean.ConstructorResolver;
import io.iridium4j.codegen.model.Elements;
import io.iridium4j.codegen.model.Mirrors;
import io.iridium4j.core.annotation.Internal;
import io.iridium4j.core.component.Inject;

import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import java.util.List;
import java.util.Optional;

/**
 * Resolves the target constructor for managed beans using {@link Inject}
 * disambiguation when multiple constructors are declared.
 */
@Internal
@ServiceProvider
public final class InjectConstructorResolver implements ConstructorResolver {

  /**
   * Selects the constructor annotated with {@link Inject} when present, or the
   * sole declared constructor when unambiguous.
   *
   * @param type the bean type to inspect
   * @return the constructor resolution outcome
   */
  @Override
  public Optional<Resolution> resolve(final TypeElement type) {
    final List<ExecutableElement> constructors = Elements.constructors(type);
    final List<ExecutableElement> injected = constructors.stream()
      .filter(element -> element.getAnnotation(Inject.class) != null)
      .toList();

    if (injected.size() > 1) {
      return Optional.of(new Resolution.Rejected(type, "type must not declare multiple @Inject constructors"));
    }

    if (injected.size() == 1) {
      final ExecutableElement target = injected.getFirst();
      if (target.getModifiers().contains(Modifier.PRIVATE)) {
        return Optional.of(new Resolution.Rejected(target, "@Inject constructor must not be private"));
      }

      return Optional.of(new Resolution.Resolved(target));
    }

    if (constructors.size() == 1) {
      final ExecutableElement target = constructors.getFirst();
      if (target.getModifiers().contains(Modifier.PRIVATE)) {
        return Optional.of(new Resolution.Rejected(target, "target bean constructor must not be private"));
      }

      return Optional.of(new Resolution.Resolved(target));
    }

    if (constructors.isEmpty()) {
      return Optional.of(new Resolution.Rejected(type, "type must have at least one constructor"));
    }

    return Optional.of(new Resolution.Rejected(
      type,
      "type has multiple constructors; annotate target constructor with @Inject"
    ));
  }
}
