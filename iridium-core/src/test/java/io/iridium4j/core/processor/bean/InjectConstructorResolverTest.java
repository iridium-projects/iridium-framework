package io.iridium4j.core.processor.bean;

import io.iridium4j.codegen.bean.ConstructorResolver;
import io.iridium4j.core.component.Inject;
import org.junit.jupiter.api.Test;

import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import java.lang.annotation.Annotation;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

final class InjectConstructorResolverTest {

  private final InjectConstructorResolver resolver = new InjectConstructorResolver();

  @Test
  void selectsSingleConstructorWithoutInjectAnnotation() {
    final ExecutableElement only = constructor(false, Set.of(Modifier.PUBLIC));
    final TypeElement type = typeWith(only);

    final var resolved = assertInstanceOf(
      ConstructorResolver.Resolution.Resolved.class,
      this.resolver.resolve(type).orElseThrow()
    );
    assertSame(only, resolved.constructor());
  }

  @Test
  void selectsInjectConstructorWhenMultipleConstructorsExist() {
    final ExecutableElement secondary = constructor(false, Set.of(Modifier.PUBLIC));
    final ExecutableElement primary = constructor(true, Set.of(Modifier.PUBLIC));
    final TypeElement type = typeWith(secondary, primary);

    final var resolved = assertInstanceOf(
      ConstructorResolver.Resolution.Resolved.class,
      this.resolver.resolve(type).orElseThrow()
    );
    assertSame(primary, resolved.constructor());
  }

  @Test
  void rejectsMultipleConstructorsWithoutInject() {
    final TypeElement type = typeWith(
      constructor(false, Set.of(Modifier.PUBLIC)),
      constructor(false, Set.of(Modifier.PUBLIC))
    );

    final var rejected = assertInstanceOf(
      ConstructorResolver.Resolution.Rejected.class,
      this.resolver.resolve(type).orElseThrow()
    );
    assertSame(type, rejected.target());
    assertEquals("type has multiple constructors; annotate target constructor with @Inject", rejected.message());
  }

  @Test
  void rejectsMultipleInjectConstructors() {
    final TypeElement type = typeWith(
      constructor(true, Set.of(Modifier.PUBLIC)),
      constructor(true, Set.of(Modifier.PUBLIC))
    );

    final var rejected = assertInstanceOf(
      ConstructorResolver.Resolution.Rejected.class,
      this.resolver.resolve(type).orElseThrow()
    );
    assertSame(type, rejected.target());
    assertEquals("type must not declare multiple @Inject constructors", rejected.message());
  }

  @Test
  void rejectsPrivateInjectConstructor() {
    final ExecutableElement privateInject = constructor(true, Set.of(Modifier.PRIVATE));
    final ExecutableElement other = constructor(false, Set.of(Modifier.PUBLIC));
    final TypeElement type = typeWith(privateInject, other);

    final var rejected = assertInstanceOf(
      ConstructorResolver.Resolution.Rejected.class,
      this.resolver.resolve(type).orElseThrow()
    );
    assertSame(privateInject, rejected.target());
    assertEquals("@Inject constructor must not be private", rejected.message());
  }

  @Test
  void rejectsSinglePrivateConstructor() {
    final ExecutableElement privateOnly = constructor(false, Set.of(Modifier.PRIVATE));
    final TypeElement type = typeWith(privateOnly);

    final var rejected = assertInstanceOf(
      ConstructorResolver.Resolution.Rejected.class,
      this.resolver.resolve(type).orElseThrow()
    );
    assertSame(privateOnly, rejected.target());
    assertEquals("target bean constructor must not be private", rejected.message());
  }

  @Test
  void rejectsTypeWithNoConstructors() {
    final TypeElement type = typeWith();

    final var rejected = assertInstanceOf(
      ConstructorResolver.Resolution.Rejected.class,
      this.resolver.resolve(type).orElseThrow()
    );
    assertSame(type, rejected.target());
    assertEquals("type must have at least one constructor", rejected.message());
  }

  private TypeElement typeWith(final ExecutableElement... constructors) {
    final TypeElement type = mock(TypeElement.class);
    when(type.getEnclosedElements()).thenAnswer(invocation -> List.<Element>of(constructors));
    return type;
  }

  private ExecutableElement constructor(final boolean inject, final Set<Modifier> modifiers) {
    final ExecutableElement constructor = mock(ExecutableElement.class);
    when(constructor.getKind()).thenAnswer(invocation -> ElementKind.CONSTRUCTOR);
    when(constructor.getModifiers()).thenAnswer(invocation -> modifiers);
    when(constructor.getAnnotationMirrors()).thenAnswer(invocation -> List.of());
    if (inject) {
      when(constructor.getAnnotation(Inject.class)).thenAnswer(invocation -> new Inject() {
        @Override
        public Class<? extends Annotation> annotationType() {
          return Inject.class;
        }
      });
    }
    return constructor;
  }
}
