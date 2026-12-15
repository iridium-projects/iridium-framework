package cc.asylum.iridium.processor.bean;

import cc.asylum.iridium.WSController;
import cc.asylum.iridium.codegen.Register;
import cc.asylum.iridium.codegen.Service;
import cc.asylum.iridium.codegen.bean.BeanContributor;
import cc.asylum.iridium.codegen.bean.BeanRegistration;
import cc.asylum.iridium.codegen.model.Mirrors;

import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeMirror;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;

/**
 * Registers implementations of {@link WSController}-annotated interfaces as
 * beans.
 *
 * <p>This lets controllers be declared as annotations on interfaces whose
 * concrete implementations are still constructible by the generated pool.
 */
@Service
public final class WSControllerContributor implements BeanContributor {

  /**
   * Registers concrete classes that implement a {@link WSController}-annotated
   * interface as beans.
   *
   * @param registration the mutable registration context
   */
  @Override
  public void contribute(final BeanRegistration registration) {
    for (final Element root : registration.processing.round().getRootElements()) {
      if (!(root instanceof final TypeElement type)
        || type.getKind() != ElementKind.CLASS
        || type.getModifiers().contains(Modifier.ABSTRACT)
        || Mirrors.meta(type, Register.class) != null) {
        continue;
      }

      if (!implementsController(registration, type)) {
        continue;
      }

      final String name = registration.beanName(type);
      if (!registration.claim(type, name)) {
        continue;
      }

      registration.put(name, registration.construct(type));
    }
  }

  private static boolean implementsController(
    final BeanRegistration registration,
    final TypeElement type) {
    final Set<String> seen = new HashSet<>();
    final Deque<TypeMirror> pending = new ArrayDeque<>(
      registration.processing.types().directSupertypes(type.asType()));

    while (!pending.isEmpty()) {
      final TypeMirror supertype = pending.removeFirst();
      if (!seen.add(supertype.toString())) {
        continue;
      }

      if (supertype instanceof final DeclaredType declared
        && declared.asElement() instanceof final TypeElement element
        && Mirrors.of(element, WSController.class) != null) {
        return true;
      }

      pending.addAll(registration.processing.types().directSupertypes(supertype));
    }

    return false;
  }
}
