package cc.asylum.iridium.codegen.model;

import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.AnnotationValue;
import javax.lang.model.element.Element;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.Types;
import java.lang.annotation.Annotation;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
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
   * Finds the meta-annotation of the given type on any of an element's
   * annotations.
   *
   * @param element the annotated element
   * @param meta the meta-annotation type to find
   * @param <A> the meta-annotation type
   * @return the meta-annotation, or {@code null} if absent
   */
  public static <A extends Annotation> A meta(final Element element, final Class<A> meta) {
    for (final AnnotationMirror mirror : element.getAnnotationMirrors()) {
      final A found = mirror.getAnnotationType().asElement().getAnnotation(meta);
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
   * @param types the type utilities used to walk supertypes
   * @param type the type whose supertypes are searched
   * @param meta the meta-annotation type to find
   * @param filter predicate the found meta-annotation must satisfy
   * @param <A> the meta-annotation type
   * @return the first matching inherited meta-annotation, or {@code null}
   */
  public static <A extends Annotation> A inheritedMeta(
      final Types types,
      final TypeElement type,
      final Class<A> meta,
      final Predicate<A> filter
  ) {
    final Set<String> seen = new HashSet<>();
    final Deque<TypeMirror> pending = new ArrayDeque<>(types.directSupertypes(type.asType()));

    while (!pending.isEmpty()) {
      final TypeMirror supertype = pending.removeFirst();
      if (!seen.add(supertype.toString())) {
        continue;
      }

      if (supertype instanceof final DeclaredType declared
          && declared.asElement() instanceof final TypeElement element) {
        final A found = meta(element, meta);
        if (found != null && filter.test(found)) {
          return found;
        }
      }

      pending.addAll(types.directSupertypes(supertype));
    }

    return null;
  }

  /**
   * Finds an annotation mirror whose annotation type carries the given
   * meta-annotation.
   *
   * @param element the annotated element
   * @param meta the meta-annotation type to match
   * @return the matching annotation mirror, or {@code null} if absent
   */
  public static AnnotationMirror withMeta(final Element element, final Class<? extends Annotation> meta) {
    for (final AnnotationMirror mirror : element.getAnnotationMirrors()) {
      if (mirror.getAnnotationType().asElement().getAnnotation(meta) != null) {
        return mirror;
      }
    }
    return null;
  }

  /**
   * Reports whether any of an element's annotations carries the given
   * meta-annotation.
   *
   * @param element the annotated element
   * @param meta the meta-annotation type to test
   * @return {@code true} if the meta-annotation is present
   */
  public static boolean hasMeta(final Element element, final Class<? extends Annotation> meta) {
    return meta(element, meta) != null;
  }

  /**
   * Finds the first annotation mirror of the given type on an element.
   *
   * @param element the annotated element
   * @param type the annotation type to find
   * @return the annotation mirror, or {@code null} if absent
   */
  public static AnnotationMirror of(final Element element, final Class<? extends Annotation> type) {
    final String name = type.getCanonicalName();
    for (final AnnotationMirror mirror : element.getAnnotationMirrors()) {
      final Element annotationElement = mirror.getAnnotationType().asElement();
      if (annotationElement instanceof final TypeElement typeElement && typeElement.getQualifiedName().contentEquals(name)) {
        return mirror;
      }
    }

    return null;
  }

  /**
   * Returns every annotation mirror of the given type on an element.
   *
   * @param element the annotated element
   * @param type the annotation type to collect
   * @return the matching annotation mirrors
   */
  public static List<AnnotationMirror> all(final Element element, final Class<? extends Annotation> type) {
    final String name = type.getCanonicalName();
    final List<AnnotationMirror> found = new ArrayList<>();
    for (final AnnotationMirror mirror : element.getAnnotationMirrors()) {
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
   * @param mirror the annotation mirror
   * @param name the member name
   * @return the member value, or {@code null} if the member is absent
   */
  public static Object member(final javax.lang.model.util.Elements elements, final AnnotationMirror mirror, final String name) {
    for (final Map.Entry<? extends ExecutableElement, ? extends AnnotationValue> entry : elements.getElementValuesWithDefaults(mirror).entrySet()) {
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
    for (final Map.Entry<? extends ExecutableElement, ? extends AnnotationValue> entry : mirror.getElementValues().entrySet()) {
      if (entry.getKey().getSimpleName().contentEquals(member)) {
        return entry.getValue().getValue();
      }
    }
    return null;
  }

  /**
   * Reads an annotation member as a string, falling back when it is absent.
   *
   * @param mirror the annotation mirror
   * @param member the member name
   * @param fallback the value to return when the member is not set
   * @return the member value or the fallback
   */
  public static String string(final AnnotationMirror mirror, final String member, final String fallback) {
    final Object value = memberValue(mirror, member);
    return value == null ? fallback : value.toString();
  }

  /**
   * Reads an annotation member as a boolean, falling back when it is absent.
   *
   * @param mirror the annotation mirror
   * @param member the member name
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
   * @param element the annotated element
   * @param type the annotation type
   * @param member the member name
   * @param fallback the value to return when the annotation or member is
   *     absent
   * @return the member value or the fallback
   */
  public static String string(final Element element, final Class<? extends Annotation> type, final String member, final String fallback) {
    return string(of(element, type), member, fallback);
  }
}
