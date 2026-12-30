package io.iridium4j.codegen.model;

import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.AnnotationValue;
import javax.lang.model.element.Element;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Name;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.Types;
import java.lang.annotation.Annotation;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Utility helpers for inspecting {@link AnnotationMirror} values during
 * annotation processing.
 *
 * <p>All methods are stateless; the class is a static utility holder.
 */
public final class Mirrors {

  private Mirrors() {
  }

  /**
   * Creates a {@link MergedAnnotations} view of {@code element} with transitive
   * meta-annotation and {@link io.iridium4j.codegen.AliasFor} resolution.
   *
   * @param elements element utilities (may be {@code null})
   * @param element  the annotated element
   * @return merged annotations view
   */
  public static MergedAnnotations merged(
    final javax.lang.model.util.Elements elements,
    final Element element
  ) {
    return MergedAnnotations.from(elements, element);
  }

  /**
   * Finds the meta-annotation of the given type directly or transitively on any
   * of an element's annotations.
   *
   * @param element the annotated element
   * @param meta    the meta-annotation type to find
   * @param <A>     the meta-annotation type
   * @return the meta-annotation, or {@code null} if absent
   */
  public static <A extends Annotation> A meta(final Element element, final Class<A> meta) {
    if (element == null || meta == null) {
      return null;
    }
    final List<? extends AnnotationMirror> mirrors = element.getAnnotationMirrors();
    if (mirrors == null || mirrors.isEmpty()) {
      return null;
    }
    final Set<String> visitedNames = new HashSet<>();
    final Set<Element> visitedElements = Collections.newSetFromMap(new IdentityHashMap<>());
    for (final AnnotationMirror mirror : mirrors) {
      final A found = findMetaTransitive(mirror, meta, visitedNames, visitedElements);
      if (found != null) {
        return found;
      }
    }
    return null;
  }

  /**
   * Finds a meta-annotation on any annotation of a type's supertypes (interfaces
   * and superclasses) that matches the given predicate.
   *
   * @param types  the type utilities used to walk supertypes
   * @param type   the type whose supertypes are searched
   * @param meta   the meta-annotation type to find
   * @param filter predicate the found meta-annotation must satisfy
   * @param <A>    the meta-annotation type
   * @return the first matching inherited meta-annotation, or {@code null}
   */
  public static <A extends Annotation> A inheritedMeta(
    final Types types,
    final TypeElement type,
    final Class<A> meta,
    final Predicate<A> filter
  ) {
    if (types == null || type == null || meta == null || filter == null || type.asType() == null) {
      return null;
    }
    final Set<String> seen = new HashSet<>();
    final List<? extends TypeMirror> direct = types.directSupertypes(type.asType());
    if (direct == null || direct.isEmpty()) {
      return null;
    }
    final Deque<TypeMirror> pending = new ArrayDeque<>(direct);

    while (!pending.isEmpty()) {
      final TypeMirror supertype = pending.removeFirst();
      if (supertype == null || !seen.add(supertype.toString())) {
        continue;
      }

      if (supertype instanceof final DeclaredType declared
        && declared.asElement() instanceof final TypeElement element) {
        final A found = meta(element, meta);
        if (found != null && filter.test(found)) {
          return found;
        }
      }

      final List<? extends TypeMirror> next = types.directSupertypes(supertype);
      if (next != null) {
        pending.addAll(next);
      }
    }

    return null;
  }

  /**
   * Finds the direct annotation mirror on {@code element} whose annotation type
   * carries the given meta-annotation (directly or transitively).
   *
   * @param element the annotated element
   * @param meta    the meta-annotation type to match
   * @return the matching direct annotation mirror, or {@code null} if absent
   */
  public static AnnotationMirror withMeta(final Element element, final Class<? extends Annotation> meta) {
    if (element == null || meta == null) {
      return null;
    }
    final List<? extends AnnotationMirror> mirrors = element.getAnnotationMirrors();
    if (mirrors == null || mirrors.isEmpty()) {
      return null;
    }
    for (final AnnotationMirror mirror : mirrors) {
      final Set<String> visitedNames = new HashSet<>();
      final Set<Element> visitedElements = Collections.newSetFromMap(new IdentityHashMap<>());
      if (findMetaTransitive(mirror, meta, visitedNames, visitedElements) != null) {
        return mirror;
      }
    }
    return null;
  }

  /**
   * Reports whether any of an element's annotations carries the given
   * meta-annotation (directly or transitively).
   *
   * @param element the annotated element
   * @param meta    the meta-annotation type to test
   * @return {@code true} if the meta-annotation is present
   */
  public static boolean hasMeta(final Element element, final Class<? extends Annotation> meta) {
    return meta(element, meta) != null;
  }

  private static <A extends Annotation> A findMetaTransitive(
    final AnnotationMirror mirror,
    final Class<A> meta,
    final Set<String> visitedNames,
    final Set<Element> visitedElements
  ) {
    if (mirror == null || mirror.getAnnotationType() == null) {
      return null;
    }
    final Element annotationElement = mirror.getAnnotationType().asElement();
    if (annotationElement == null) {
      return null;
    }

    final String fqcn = qualifiedNameOf(annotationElement);
    if (fqcn != null) {
      if (fqcn.startsWith("java.lang.annotation.") && !fqcn.equals(meta.getCanonicalName())) {
        return null;
      }
      if (!visitedNames.add(fqcn)) {
        return null;
      }
    } else if (!visitedElements.add(annotationElement)) {
      return null;
    }

    // Check direct getAnnotation first so both real javac elements and Mockito mocks match.
    final A direct = annotationElement.getAnnotation(meta);
    if (direct != null) {
      return direct;
    }

    final List<? extends AnnotationMirror> nestedMirrors = annotationElement.getAnnotationMirrors();
    if (nestedMirrors == null || nestedMirrors.isEmpty()) {
      return null;
    }
    for (final AnnotationMirror nested : nestedMirrors) {
      final A found = findMetaTransitive(nested, meta, visitedNames, visitedElements);
      if (found != null) {
        return found;
      }
    }
    return null;
  }

  private static String qualifiedNameOf(final Element element) {
    if (element instanceof final TypeElement typeElement) {
      final Name name = typeElement.getQualifiedName();
      if (name != null) {
        final String text = name.toString();
        if (!text.isEmpty()) {
          return text;
        }
      }
    }
    return null;
  }

  /**
   * Finds the first annotation mirror of the given type on an element.
   *
   * @param element the annotated element
   * @param type    the annotation type to find
   * @return the annotation mirror, or {@code null} if absent
   */
  public static AnnotationMirror of(final Element element, final Class<? extends Annotation> type) {
    if (element == null || type == null) {
      return null;
    }
    final List<? extends AnnotationMirror> mirrors = element.getAnnotationMirrors();
    if (mirrors == null) {
      return null;
    }
    final String name = type.getCanonicalName();
    for (final AnnotationMirror mirror : mirrors) {
      if (mirror == null || mirror.getAnnotationType() == null) {
        continue;
      }
      final Element annotationElement = mirror.getAnnotationType().asElement();
      if (annotationElement instanceof final TypeElement typeElement
        && typeElement.getQualifiedName() != null
        && typeElement.getQualifiedName().contentEquals(name)) {
        return mirror;
      }
    }

    return null;
  }

  /**
   * Returns every annotation mirror of the given type on an element.
   *
   * @param element the annotated element
   * @param type    the annotation type to collect
   * @return the matching annotation mirrors
   */
  public static List<AnnotationMirror> all(final Element element, final Class<? extends Annotation> type) {
    if (element == null || type == null) {
      return List.of();
    }
    final List<? extends AnnotationMirror> mirrors = element.getAnnotationMirrors();
    if (mirrors == null) {
      return List.of();
    }
    final String name = type.getCanonicalName();
    final List<AnnotationMirror> found = new ArrayList<>();
    for (final AnnotationMirror mirror : mirrors) {
      if (qualified(mirror).equals(name)) {
        found.add(mirror);
      }
    }
    return found;
  }

  /**
   * Returns the qualified name of an annotation's type.
   *
   * @param mirror the annotation mirror
   * @return the annotation type's qualified name
   */
  public static String qualified(final AnnotationMirror mirror) {
    return ((TypeElement) mirror.getAnnotationType().asElement()).getQualifiedName().toString();
  }

  /**
   * Reads an annotation member value, using declared defaults.
   *
   * @param elements the element utilities
   * @param mirror   the annotation mirror
   * @param name     the member name
   * @return the member value, or {@code null} if the member is absent
   */
  public static Object member(
    final javax.lang.model.util.Elements elements,
    final AnnotationMirror mirror,
    final String name
  ) {
    for (final Map.Entry<? extends ExecutableElement, ? extends AnnotationValue> entry
      : elements.getElementValuesWithDefaults(mirror).entrySet()) {
      if (entry.getKey().getSimpleName().contentEquals(name)) {
        return entry.getValue().getValue();
      }
    }
    return null;
  }

  /**
   * Reads an explicitly set annotation member value.
   *
   * @param mirror the annotation mirror; may be {@code null}
   * @param member the member name
   * @return the member value, or {@code null} if absent or the mirror is null
   */
  public static Object memberValue(final AnnotationMirror mirror, final String member) {
    if (mirror == null) {
      return null;
    }
    final Map<? extends ExecutableElement, ? extends AnnotationValue> values = mirror.getElementValues();
    if (values == null) {
      return null;
    }
    for (final Map.Entry<? extends ExecutableElement, ? extends AnnotationValue> entry : values.entrySet()) {
      if (entry.getKey().getSimpleName().contentEquals(member)) {
        return entry.getValue().getValue();
      }
    }
    return null;
  }

  /**
   * Reads an annotation member as a string, falling back when it is absent.
   *
   * @param mirror   the annotation mirror
   * @param member   the member name
   * @param fallback the value to return when the member is not set
   * @return the member value or the fallback
   */
  public static String string(final AnnotationMirror mirror, final String member, final String fallback) {
    final Object value = memberValue(mirror, member);
    return value == null ? fallback : value.toString();
  }

  /**
   * Reads an annotation member as a string list.
   *
   * @param mirror the annotation mirror
   * @param member the member name
   * @return immutable list of string values (empty when absent)
   */
  public static List<String> strings(final AnnotationMirror mirror, final String member) {
    final Object value = memberValue(mirror, member);
    if (value == null) {
      return List.of();
    }
    if (value instanceof final List<?> list) {
      final List<String> result = new ArrayList<>(list.size());
      for (final Object item : list) {
        final Object unwrapped = item instanceof final AnnotationValue av ? av.getValue() : item;
        if (unwrapped != null) {
          result.add(unwrapped.toString());
        }
      }
      return List.copyOf(result);
    }
    return List.of(value.toString());
  }

  /**
   * Reads an enum constant member name from an annotation mirror.
   *
   * @param mirror the annotation mirror
   * @param member the member name
   * @return enum constant simple name, if present
   */
  public static Optional<String> enumName(final AnnotationMirror mirror, final String member) {
    final Object value = memberValue(mirror, member);
    if (value instanceof final VariableElement variable) {
      return Optional.of(variable.getSimpleName().toString());
    }
    if (value instanceof final Enum<?> constant) {
      return Optional.of(constant.name());
    }
    return Optional.empty();
  }

  /**
   * Reads a class-valued member as a {@link TypeMirror}.
   *
   * @param mirror the annotation mirror
   * @param member the member name
   * @return type mirror, if present
   */
  public static Optional<TypeMirror> typeMirror(final AnnotationMirror mirror, final String member) {
    final Object value = memberValue(mirror, member);
    return value instanceof final TypeMirror typeMirror ? Optional.of(typeMirror) : Optional.empty();
  }

  /**
   * Reads a class-array member as a list of {@link TypeMirror}s.
   *
   * @param mirror the annotation mirror
   * @param member the member name
   * @return immutable list of type mirrors
   */
  public static List<TypeMirror> typeMirrors(final AnnotationMirror mirror, final String member) {
    final Object value = memberValue(mirror, member);
    if (value == null) {
      return List.of();
    }
    if (value instanceof final List<?> list) {
      final List<TypeMirror> result = new ArrayList<>(list.size());
      for (final Object item : list) {
        final Object unwrapped = item instanceof final AnnotationValue av ? av.getValue() : item;
        if (unwrapped instanceof final TypeMirror typeMirror) {
          result.add(typeMirror);
        }
      }
      return List.copyOf(result);
    }
    if (value instanceof final TypeMirror typeMirror) {
      return List.of(typeMirror);
    }
    return List.of();
  }

  /**
   * Reads an annotation member as a boolean, falling back when it is absent.
   *
   * @param mirror   the annotation mirror
   * @param member   the member name
   * @param fallback the value to return when the member is not set
   * @return the member value or the fallback
   */
  public static boolean bool(final AnnotationMirror mirror, final String member, final boolean fallback) {
    final Object value = memberValue(mirror, member);
    return value instanceof final Boolean bool ? bool : fallback;
  }

  /**
   * Reads a string member of an annotation found on an element.
   *
   * @param element  the annotated element
   * @param type     the annotation type
   * @param member   the member name
   * @param fallback the value to return when the annotation or member is absent
   * @return the member value or the fallback
   */
  public static String string(
    final Element element,
    final Class<? extends Annotation> type,
    final String member,
    final String fallback
  ) {
    return string(of(element, type), member, fallback);
  }
}
