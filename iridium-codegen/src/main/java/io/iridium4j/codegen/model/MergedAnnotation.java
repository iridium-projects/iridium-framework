package io.iridium4j.codegen.model;

import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.AnnotationValue;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.Elements;
import java.lang.annotation.Annotation;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Resolved view of an annotation occurrence discovered directly or through
 * meta-annotations, with {@link io.iridium4j.codegen.AliasFor} attribute
 * overrides and declared defaults already merged.
 */
public final class MergedAnnotation {

  private final AnnotationMirror mirror;
  private final TypeElement annotationType;
  private final String qualifiedName;
  private final int distance;
  private final MergedAnnotation metaSource;
  private final Map<String, Object> attributes;
  private final Elements elements;

  MergedAnnotation(
    final AnnotationMirror mirror,
    final TypeElement annotationType,
    final String qualifiedName,
    final int distance,
    final MergedAnnotation metaSource,
    final Map<String, Object> attributes,
    final Elements elements
  ) {
    this.mirror = Objects.requireNonNull(mirror, "mirror must not be null");
    this.annotationType = annotationType;
    this.qualifiedName = Objects.requireNonNull(qualifiedName, "qualifiedName must not be null");
    this.distance = distance;
    this.metaSource = metaSource;
    this.attributes = Collections.unmodifiableMap(new LinkedHashMap<>(attributes));
    this.elements = elements;
  }

  /**
   * Returns the underlying annotation mirror.
   *
   * @return the annotation mirror
   */
  public AnnotationMirror mirror() {
    return this.mirror;
  }

  /**
   * Returns the annotation type element, or {@code null} when unavailable.
   *
   * @return the annotation type element
   */
  public TypeElement annotationType() {
    return this.annotationType;
  }

  /**
   * Returns the fully qualified name of this annotation type.
   *
   * @return qualified annotation type name
   */
  public String qualifiedName() {
    return this.qualifiedName;
  }

  /**
   * Returns the distance from the annotated element ({@code 0} when directly
   * present, {@code 1+} when discovered through meta-annotations).
   *
   * @return meta-annotation distance
   */
  public int distance() {
    return this.distance;
  }

  /**
   * Returns {@code true} when this annotation is directly present on the target
   * element ({@code distance() == 0}).
   *
   * @return {@code true} if directly present
   */
  public boolean isDirectlyPresent() {
    return this.distance == 0;
  }

  /**
   * Returns the immediate outer annotation that declared this meta-annotation,
   * or {@code null} when directly present.
   *
   * @return the meta-annotation source, or {@code null}
   */
  public MergedAnnotation metaSource() {
    return this.metaSource;
  }

  /**
   * Returns the root (distance 0) annotation on the target element that led to
   * this annotation.
   *
   * @return the root merged annotation
   */
  public MergedAnnotation root() {
    MergedAnnotation current = this;
    while (current.metaSource != null) {
      current = current.metaSource;
    }
    return current;
  }

  /**
   * Reports whether this annotation type is transitively meta-annotated with
   * {@code meta}.
   *
   * @param meta the meta-annotation type
   * @return {@code true} if present
   */
  public boolean hasMeta(final Class<? extends Annotation> meta) {
    if (this.annotationType == null) {
      return false;
    }
    return Mirrors.hasMeta(this.annotationType, meta) || this.annotationType.getAnnotation(meta) != null;
  }

  /**
   * Returns an unmodifiable snapshot of all resolved attribute values.
   *
   * @return attribute name to raw value map
   */
  public Map<String, Object> attributes() {
    return this.attributes;
  }

  /**
   * Returns the raw resolved attribute value, or {@code null} if absent.
   *
   * @param name attribute name
   * @return resolved value or {@code null}
   */
  public Object getValue(final String name) {
    return this.attributes.get(name);
  }

  /**
   * Returns a string attribute value, or an empty string when absent.
   *
   * @param name attribute name
   * @return string value or {@code ""}
   */
  public String string(final String name) {
    return this.string(name, "");
  }

  /**
   * Returns a string attribute value, or {@code fallback} when absent.
   *
   * @param name     attribute name
   * @param fallback default value when absent
   * @return string value or fallback
   */
  public String string(final String name, final String fallback) {
    final Object value = this.getValue(name);
    if (value == null) {
      return fallback;
    }
    return value.toString();
  }

  /**
   * Returns a string-array attribute as an immutable list of strings.
   *
   * @param name attribute name
   * @return list of strings (empty when absent)
   */
  public List<String> strings(final String name) {
    final Object value = this.getValue(name);
    if (value == null) {
      return List.of();
    }
    if (value instanceof final List<?> list) {
      final List<String> result = new ArrayList<>(list.size());
      for (final Object item : list) {
        final Object unwrapped = unwrap(item);
        if (unwrapped != null) {
          result.add(unwrapped.toString());
        }
      }
      return List.copyOf(result);
    }
    return List.of(value.toString());
  }

  /**
   * Returns an {@code int} attribute value, defaulting to {@code 0}.
   *
   * @param name attribute name
   * @return integer value
   */
  public int integer(final String name) {
    return this.integer(name, 0);
  }

  /**
   * Returns an {@code int} attribute value, or {@code fallback} when absent.
   *
   * @param name     attribute name
   * @param fallback default value when absent
   * @return integer value
   */
  public int integer(final String name, final int fallback) {
    final Object value = this.getValue(name);
    return value instanceof final Number number ? number.intValue() : fallback;
  }

  /**
   * Returns a {@code long} attribute value, defaulting to {@code 0L}.
   *
   * @param name attribute name
   * @return long value
   */
  public long longValue(final String name) {
    return this.longValue(name, 0L);
  }

  /**
   * Returns a {@code long} attribute value, or {@code fallback} when absent.
   *
   * @param name     attribute name
   * @param fallback default value when absent
   * @return long value
   */
  public long longValue(final String name, final long fallback) {
    final Object value = this.getValue(name);
    return value instanceof final Number number ? number.longValue() : fallback;
  }

  /**
   * Returns a {@code double} attribute value, or {@code fallback} when absent.
   *
   * @param name     attribute name
   * @param fallback default value when absent
   * @return double value
   */
  public double doubleValue(final String name, final double fallback) {
    final Object value = this.getValue(name);
    return value instanceof final Number number ? number.doubleValue() : fallback;
  }

  /**
   * Returns a {@code boolean} attribute value, defaulting to {@code false}.
   *
   * @param name attribute name
   * @return boolean value
   */
  public boolean bool(final String name) {
    return this.bool(name, false);
  }

  /**
   * Returns a {@code boolean} attribute value, or {@code fallback} when absent.
   *
   * @param name     attribute name
   * @param fallback default value when absent
   * @return boolean value
   */
  public boolean bool(final String name, final boolean fallback) {
    final Object value = this.getValue(name);
    return value instanceof final Boolean bool ? bool : fallback;
  }

  /**
   * Returns the simple constant name of an enum attribute.
   *
   * @param name attribute name
   * @return enum constant name, if present
   */
  public Optional<String> enumName(final String name) {
    final Object value = this.getValue(name);
    return extractEnumName(value);
  }

  /**
   * Returns a typed enum constant attribute value.
   *
   * @param name     attribute name
   * @param enumType target enum class
   * @param <E>      enum type
   * @return resolved enum constant, if present
   */
  public <E extends Enum<E>> Optional<E> enumValue(final String name, final Class<E> enumType) {
    Objects.requireNonNull(enumType, "enumType must not be null");
    final Object value = this.getValue(name);
    if (enumType.isInstance(value)) {
      return Optional.of(enumType.cast(value));
    }
    return extractEnumName(value).map(constant -> Enum.valueOf(enumType, constant));
  }

  /**
   * Returns an enum-array attribute as an immutable list of enum constants.
   *
   * @param name     attribute name
   * @param enumType target enum class
   * @param <E>      enum type
   * @return list of enum constants
   */
  public <E extends Enum<E>> List<E> enumConstants(final String name, final Class<E> enumType) {
    Objects.requireNonNull(enumType, "enumType must not be null");
    final Object value = this.getValue(name);
    if (value == null) {
      return List.of();
    }
    if (value instanceof final List<?> list) {
      final List<E> result = new ArrayList<>(list.size());
      for (final Object item : list) {
        final Object unwrapped = unwrap(item);
        if (enumType.isInstance(unwrapped)) {
          result.add(enumType.cast(unwrapped));
        } else {
          extractEnumName(unwrapped).ifPresent(constant -> result.add(Enum.valueOf(enumType, constant)));
        }
      }
      return List.copyOf(result);
    }
    return this.enumValue(name, enumType).map(List::of).orElseGet(List::of);
  }

  /**
   * Returns a {@code Class<?>} attribute as a {@link TypeMirror}.
   *
   * @param name attribute name
   * @return type mirror, if present
   */
  public Optional<TypeMirror> typeMirror(final String name) {
    final Object value = this.getValue(name);
    return value instanceof final TypeMirror mirrorValue ? Optional.of(mirrorValue) : Optional.empty();
  }

  /**
   * Returns a {@code Class<?>[]} attribute as an immutable list of
   * {@link TypeMirror}s.
   *
   * @param name attribute name
   * @return list of type mirrors
   */
  public List<TypeMirror> typeMirrors(final String name) {
    final Object value = this.getValue(name);
    if (value == null) {
      return List.of();
    }
    if (value instanceof final List<?> list) {
      final List<TypeMirror> result = new ArrayList<>(list.size());
      for (final Object item : list) {
        final Object unwrapped = unwrap(item);
        if (unwrapped instanceof final TypeMirror mirrorValue) {
          result.add(mirrorValue);
        }
      }
      return List.copyOf(result);
    }
    if (value instanceof final TypeMirror mirrorValue) {
      return List.of(mirrorValue);
    }
    return List.of();
  }

  /**
   * Returns a nested annotation attribute wrapped as a {@link MergedAnnotation}.
   *
   * @param name attribute name
   * @return nested merged annotation, if present
   */
  public Optional<MergedAnnotation> nested(final String name) {
    final Object value = this.getValue(name);
    if (value instanceof final AnnotationMirror nestedMirror) {
      return Optional.of(MergedAnnotations.fromMirror(this.elements, nestedMirror));
    }
    return Optional.empty();
  }

  /**
   * Returns a nested annotation-array attribute as a list of
   * {@link MergedAnnotation}s.
   *
   * @param name attribute name
   * @return list of nested merged annotations
   */
  public List<MergedAnnotation> nestedList(final String name) {
    final Object value = this.getValue(name);
    if (value == null) {
      return List.of();
    }
    if (value instanceof final List<?> list) {
      final List<MergedAnnotation> result = new ArrayList<>(list.size());
      for (final Object item : list) {
        final Object unwrapped = unwrap(item);
        if (unwrapped instanceof final AnnotationMirror nestedMirror) {
          result.add(MergedAnnotations.fromMirror(this.elements, nestedMirror));
        }
      }
      return List.copyOf(result);
    }
    if (value instanceof final AnnotationMirror nestedMirror) {
      return List.of(MergedAnnotations.fromMirror(this.elements, nestedMirror));
    }
    return List.of();
  }

  private static Object unwrap(final Object item) {
    return item instanceof final AnnotationValue annotationValue ? annotationValue.getValue() : item;
  }

  private static Optional<String> extractEnumName(final Object value) {
    if (value instanceof final VariableElement variable) {
      return Optional.of(variable.getSimpleName().toString());
    }
    if (value instanceof final Enum<?> constant) {
      return Optional.of(constant.name());
    }
    if (value instanceof final String text && !text.isEmpty()) {
      return Optional.of(text);
    }
    return Optional.empty();
  }
}
