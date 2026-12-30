package io.iridium4j.codegen.model;

import io.iridium4j.codegen.AliasFor;
import io.iridium4j.codegen.Processing;

import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.AnnotationValue;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Name;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import java.lang.annotation.Annotation;
import java.lang.annotation.Repeatable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Compile-time meta-annotation resolver supporting transitive composition,
 * {@link AliasFor} attribute forwarding (both same-annotation and multi-hop),
 * {@link Repeatable} container unwrapping, and optional supertype hierarchy
 * traversal.
 */
public final class MergedAnnotations {

  private static final String ANNOTATION_BASE = Annotation.class.getCanonicalName();

  private final List<MergedAnnotation> annotations;

  private MergedAnnotations(final List<MergedAnnotation> annotations) {
    this.annotations = List.copyOf(annotations);
  }

  /**
   * Controls how annotations are discovered on a target element.
   */
  public enum SearchStrategy {
    /**
     * Inspects only annotations declared directly on the element (and their
     * transitive meta-annotations).
     */
    DIRECT,
    /**
     * Inspects the element as well as its supertypes (interfaces and
     * superclasses) when the element is a {@link TypeElement}.
     */
    TYPE_HIERARCHY
  }

  /**
   * Resolves direct and meta-annotations on {@code element}.
   *
   * @param element the annotated element
   * @return resolved annotations view
   */
  public static MergedAnnotations from(final Element element) {
    return from(null, null, element, SearchStrategy.DIRECT);
  }

  /**
   * Resolves direct and meta-annotations on {@code element}.
   *
   * @param elements element utilities (may be {@code null})
   * @param element  the annotated element
   * @return resolved annotations view
   */
  public static MergedAnnotations from(final Elements elements, final Element element) {
    return from(elements, null, element, SearchStrategy.DIRECT);
  }

  /**
   * Resolves direct and meta-annotations on {@code element} using the current
   * processing context.
   *
   * @param processing the annotation-processing context
   * @param element    the annotated element
   * @return resolved annotations view
   */
  public static MergedAnnotations from(final Processing processing, final Element element) {
    return from(processing, element, SearchStrategy.DIRECT);
  }

  /**
   * Resolves annotations on {@code element} using the given search strategy.
   *
   * @param processing the annotation-processing context
   * @param element    the annotated element
   * @param strategy   traversal strategy
   * @return resolved annotations view
   */
  public static MergedAnnotations from(
    final Processing processing,
    final Element element,
    final SearchStrategy strategy
  ) {
    final Elements elements = processing == null ? null : processing.elements();
    final Types types = processing == null ? null : processing.types();
    return from(elements, types, element, strategy);
  }

  /**
   * Resolves annotations on {@code element} with explicit utilities and
   * strategy.
   *
   * @param elements element utilities (may be {@code null})
   * @param types    type utilities (required for {@link SearchStrategy#TYPE_HIERARCHY})
   * @param element  the annotated element
   * @param strategy traversal strategy
   * @return resolved annotations view
   */
  public static MergedAnnotations from(
    final Elements elements,
    final Types types,
    final Element element,
    final SearchStrategy strategy
  ) {
    if (element == null) {
      return new MergedAnnotations(List.of());
    }

    final SearchStrategy effective = strategy == null ? SearchStrategy.DIRECT : strategy;
    final List<MergedAnnotation> collected = new ArrayList<>();
    final List<Element> targets = collectTargets(element, types, effective);

    for (int targetIndex = 0; targetIndex < targets.size(); targetIndex++) {
      final Element target = targets.get(targetIndex);
      final List<? extends AnnotationMirror> mirrors = target.getAnnotationMirrors();
      if (mirrors == null) {
        continue;
      }

      final int baseDistance = targetIndex;
      for (final AnnotationMirror mirror : mirrors) {
        visitMirror(
          mirror,
          baseDistance,
          null,
          Map.of(),
          new HashSet<>(),
          elements,
          collected
        );
      }
    }

    collected.sort(Comparator.comparingInt(MergedAnnotation::distance));
    return new MergedAnnotations(collected);
  }

  /**
   * Resolves a single standalone {@link AnnotationMirror} (for example, a
   * nested annotation value) into a {@link MergedAnnotation}.
   *
   * @param elements element utilities (may be {@code null})
   * @param mirror   the annotation mirror
   * @return merged view of the mirror
   */
  public static MergedAnnotation fromMirror(final Elements elements, final AnnotationMirror mirror) {
    Objects.requireNonNull(mirror, "mirror must not be null");
    final TypeElement annotationType = asTypeElement(mirror);
    final String fqcn = qualifiedNameOf(annotationType);
    final ResolvedNode resolved = resolveNode(mirror, annotationType, fqcn, Map.of(), elements);
    return new MergedAnnotation(
      mirror,
      annotationType,
      fqcn,
      0,
      null,
      resolved.effectiveValues,
      elements
    );
  }

  /**
   * Reports whether an annotation of the given type is present directly or as a
   * meta-annotation.
   *
   * @param annotationType the annotation class to look for
   * @return {@code true} if present
   */
  public boolean isPresent(final Class<? extends Annotation> annotationType) {
    Objects.requireNonNull(annotationType, "annotationType must not be null");
    return this.isPresent(annotationType.getCanonicalName());
  }

  /**
   * Reports whether an annotation with the given qualified name is present
   * directly or as a meta-annotation.
   *
   * @param qualifiedName the annotation's qualified name
   * @return {@code true} if present
   */
  public boolean isPresent(final String qualifiedName) {
    return this.get(qualifiedName).isPresent();
  }

  /**
   * Returns the closest occurrence of {@code annotationType}, if present.
   *
   * @param annotationType the annotation class to look for
   * @return closest matching merged annotation
   */
  public Optional<MergedAnnotation> get(final Class<? extends Annotation> annotationType) {
    Objects.requireNonNull(annotationType, "annotationType must not be null");
    return this.get(annotationType.getCanonicalName());
  }

  /**
   * Returns the closest occurrence of the named annotation type, if present.
   *
   * @param qualifiedName the annotation's qualified name
   * @return closest matching merged annotation
   */
  public Optional<MergedAnnotation> get(final String qualifiedName) {
    if (qualifiedName == null) {
      return Optional.empty();
    }
    for (final MergedAnnotation annotation : this.annotations) {
      if (qualifiedName.equals(annotation.qualifiedName())) {
        return Optional.of(annotation);
      }
    }
    return Optional.empty();
  }

  /**
   * Returns all occurrences of {@code annotationType} (including unwrapped
   * {@link Repeatable} occurrences and meta-annotation occurrences), ordered
   * closest-first.
   *
   * @param annotationType the annotation class to match
   * @return matching merged annotations
   */
  public List<MergedAnnotation> all(final Class<? extends Annotation> annotationType) {
    Objects.requireNonNull(annotationType, "annotationType must not be null");
    return this.all(annotationType.getCanonicalName());
  }

  /**
   * Returns all occurrences of the named annotation type, ordered
   * closest-first.
   *
   * @param qualifiedName the annotation's qualified name
   * @return matching merged annotations
   */
  public List<MergedAnnotation> all(final String qualifiedName) {
    if (qualifiedName == null) {
      return List.of();
    }
    final List<MergedAnnotation> result = new ArrayList<>();
    for (final MergedAnnotation annotation : this.annotations) {
      if (qualifiedName.equals(annotation.qualifiedName())) {
        result.add(annotation);
      }
    }
    return List.copyOf(result);
  }

  /**
   * Returns all discovered annotations whose annotation type is directly or
   * transitively meta-annotated with {@code metaAnnotationType}.
   *
   * @param metaAnnotationType the required meta-annotation
   * @return matching merged annotations, ordered closest-first
   */
  public List<MergedAnnotation> allWithMeta(final Class<? extends Annotation> metaAnnotationType) {
    Objects.requireNonNull(metaAnnotationType, "metaAnnotationType must not be null");
    final List<MergedAnnotation> result = new ArrayList<>();
    for (final MergedAnnotation annotation : this.annotations) {
      if (annotation.hasMeta(metaAnnotationType)) {
        result.add(annotation);
      }
    }
    return List.copyOf(result);
  }

  /**
   * Returns all resolved annotations (direct and meta-annotations) ordered
   * closest-first.
   *
   * @return all merged annotations
   */
  public List<MergedAnnotation> all() {
    return this.annotations;
  }

  private static List<Element> collectTargets(
    final Element root,
    final Types types,
    final SearchStrategy strategy
  ) {
    final List<Element> targets = new ArrayList<>();
    targets.add(root);
    if (strategy != SearchStrategy.TYPE_HIERARCHY || types == null || !(root instanceof final TypeElement type)) {
      return targets;
    }

    final Set<String> seen = new HashSet<>();
    final String rootName = qualifiedNameOf(type);
    if (!rootName.isEmpty()) {
      seen.add(rootName);
    }

    final Deque<TypeMirror> queue = new ArrayDeque<>();
    final List<? extends TypeMirror> initialSupertypes = type.asType() == null ? List.of() : types.directSupertypes(type.asType());
    if (initialSupertypes != null) {
      queue.addAll(initialSupertypes);
    }

    while (!queue.isEmpty()) {
      final TypeMirror supertype = queue.removeFirst();
      if (!(supertype instanceof final DeclaredType declared)
        || !(declared.asElement() instanceof final TypeElement superElement)) {
        continue;
      }
      final String name = qualifiedNameOf(superElement);
      if (name.isEmpty() || "java.lang.Object".equals(name) || !seen.add(name)) {
        continue;
      }
      targets.add(superElement);
      final List<? extends TypeMirror> next = types.directSupertypes(supertype);
      if (next != null) {
        queue.addAll(next);
      }
    }

    return targets;
  }

  private static void visitMirror(
    final AnnotationMirror mirror,
    final int distance,
    final MergedAnnotation metaSource,
    final Map<String, Map<String, OverrideValue>> incomingOverrides,
    final Set<String> activePath,
    final Elements elements,
    final List<MergedAnnotation> out
  ) {
    if (mirror == null) {
      return;
    }

    final TypeElement annotationType = asTypeElement(mirror);
    final String fqcn = qualifiedNameOf(annotationType);
    if (fqcn.isEmpty()) {
      return;
    }
    if (distance > 0 && isIgnorableMetaAnnotation(fqcn)) {
      return;
    }
    if (!activePath.add(fqcn)) {
      return;
    }

    try {
      final ResolvedNode resolved = resolveNode(mirror, annotationType, fqcn, incomingOverrides, elements);
      final MergedAnnotation merged = new MergedAnnotation(
        mirror,
        annotationType,
        fqcn,
        distance,
        metaSource,
        resolved.effectiveValues,
        elements
      );
      out.add(merged);

      // Unwrap @Repeatable container annotations into their contained elements at the same distance.
      final List<AnnotationMirror> repeated = unwrapRepeatableContainer(annotationType, resolved.effectiveValues);
      if (!repeated.isEmpty()) {
        for (final AnnotationMirror item : repeated) {
          visitMirror(item, distance, metaSource, incomingOverrides, activePath, elements, out);
        }
      }

      if (annotationType == null || isIgnorableMetaAnnotation(fqcn)) {
        return;
      }

      final List<? extends AnnotationMirror> metaMirrors = annotationType.getAnnotationMirrors();
      if (metaMirrors == null || metaMirrors.isEmpty()) {
        return;
      }

      final Map<String, Map<String, OverrideValue>> childOverrides = propagateOverrides(
        fqcn,
        resolved,
        incomingOverrides
      );

      for (final AnnotationMirror metaMirror : metaMirrors) {
        visitMirror(metaMirror, distance + 1, merged, childOverrides, activePath, elements, out);
      }
    } finally {
      activePath.remove(fqcn);
    }
  }

  private static ResolvedNode resolveNode(
    final AnnotationMirror mirror,
    final TypeElement annotationType,
    final String fqcn,
    final Map<String, Map<String, OverrideValue>> incomingOverrides,
    final Elements elements
  ) {
    final Map<String, Object> defaults = new LinkedHashMap<>();
    final List<AliasSpec> aliases = new ArrayList<>();

    if (annotationType != null) {
      final List<? extends Element> enclosed = annotationType.getEnclosedElements();
      if (enclosed != null) {
        for (final Element member : enclosed) {
          if (member.getKind() != ElementKind.METHOD || !(member instanceof final ExecutableElement method)) {
            continue;
          }
          final String attrName = method.getSimpleName().toString();
          final AnnotationValue defaultVal = method.getDefaultValue();
          if (defaultVal != null) {
            defaults.put(attrName, defaultVal.getValue());
          }
          final AliasSpec alias = readAliasFor(method, fqcn, attrName);
          if (alias != null) {
            aliases.add(alias);
          }
        }
      }
    }

    if (elements != null) {
      try {
        final Map<? extends ExecutableElement, ? extends AnnotationValue> withDefaults =
          elements.getElementValuesWithDefaults(mirror);
        if (withDefaults != null) {
          for (final Map.Entry<? extends ExecutableElement, ? extends AnnotationValue> entry : withDefaults.entrySet()) {
            final String attrName = entry.getKey().getSimpleName().toString();
            defaults.putIfAbsent(attrName, entry.getValue().getValue());
          }
        }
      } catch (final RuntimeException ignored) {
        // Mockito mocks may leave getElementValuesWithDefaults unstubbed or return null.
      }
    }

    final Map<String, Object> explicit = new LinkedHashMap<>();
    final Map<? extends ExecutableElement, ? extends AnnotationValue> rawExplicit = mirror.getElementValues();
    if (rawExplicit != null) {
      for (final Map.Entry<? extends ExecutableElement, ? extends AnnotationValue> entry : rawExplicit.entrySet()) {
        if (entry.getKey() != null && entry.getValue() != null) {
          explicit.put(entry.getKey().getSimpleName().toString(), entry.getValue().getValue());
        }
      }
    }

    final Map<String, Object> effective = new LinkedHashMap<>(defaults);
    effective.putAll(explicit);
    final Set<String> explicitlySet = new HashSet<>(explicit.keySet());

    // Apply same-annotation @AliasFor bindings (explicit values win over defaults).
    applySameAnnotationAliases(fqcn, aliases, effective, explicitlySet);

    // Overlay ancestor @AliasFor overrides targeting this annotation type.
    final Map<String, OverrideValue> targeted = incomingOverrides.get(fqcn);
    if (targeted != null && !targeted.isEmpty()) {
      final Set<String> overriddenAttrs = new HashSet<>();
      for (final Map.Entry<String, OverrideValue> entry : targeted.entrySet()) {
        final String attr = entry.getKey();
        final OverrideValue override = entry.getValue();
        final boolean targetWasExplicit = explicit.containsKey(attr);
        final Object ownDefault = defaults.get(attr);
        final boolean shouldApply = override.explicit()
          || !targetWasExplicit
          || !Objects.equals(override.value(), ownDefault);
        if (shouldApply) {
          effective.put(attr, override.value());
          overriddenAttrs.add(attr);
          if (override.explicit()) {
            explicitlySet.add(attr);
          }
        }
      }
      if (!overriddenAttrs.isEmpty()) {
        propagateSameAnnotationOverrides(fqcn, aliases, effective, explicitlySet, overriddenAttrs);
      }
    }

    return new ResolvedNode(effective, explicitlySet, aliases);
  }

  private static void applySameAnnotationAliases(
    final String fqcn,
    final List<AliasSpec> aliases,
    final Map<String, Object> effective,
    final Set<String> explicitlySet
  ) {
    boolean changed = true;
    int guard = 0;
    while (changed && guard++ < aliases.size() + 2) {
      changed = false;
      for (final AliasSpec alias : aliases) {
        if (!fqcn.equals(alias.targetAnnotation()) || alias.sourceAttribute().equals(alias.targetAttribute())) {
          continue;
        }
        final boolean srcExplicit = explicitlySet.contains(alias.sourceAttribute());
        final boolean dstExplicit = explicitlySet.contains(alias.targetAttribute());
        if (srcExplicit && !dstExplicit && effective.containsKey(alias.sourceAttribute())) {
          effective.put(alias.targetAttribute(), effective.get(alias.sourceAttribute()));
          explicitlySet.add(alias.targetAttribute());
          changed = true;
        } else if (dstExplicit && !srcExplicit && effective.containsKey(alias.targetAttribute())) {
          effective.put(alias.sourceAttribute(), effective.get(alias.targetAttribute()));
          explicitlySet.add(alias.sourceAttribute());
          changed = true;
        }
      }
    }
  }

  private static void propagateSameAnnotationOverrides(
    final String fqcn,
    final List<AliasSpec> aliases,
    final Map<String, Object> effective,
    final Set<String> explicitlySet,
    final Set<String> overriddenAttrs
  ) {
    boolean changed = true;
    int guard = 0;
    while (changed && guard++ < aliases.size() + 2) {
      changed = false;
      for (final AliasSpec alias : aliases) {
        if (!fqcn.equals(alias.targetAnnotation()) || alias.sourceAttribute().equals(alias.targetAttribute())) {
          continue;
        }
        final boolean srcOverridden = overriddenAttrs.contains(alias.sourceAttribute());
        final boolean dstOverridden = overriddenAttrs.contains(alias.targetAttribute());
        if (srcOverridden && !dstOverridden) {
          effective.put(alias.targetAttribute(), effective.get(alias.sourceAttribute()));
          overriddenAttrs.add(alias.targetAttribute());
          if (explicitlySet.contains(alias.sourceAttribute())) {
            explicitlySet.add(alias.targetAttribute());
          }
          changed = true;
        } else if (dstOverridden && !srcOverridden) {
          effective.put(alias.sourceAttribute(), effective.get(alias.targetAttribute()));
          overriddenAttrs.add(alias.sourceAttribute());
          if (explicitlySet.contains(alias.targetAttribute())) {
            explicitlySet.add(alias.sourceAttribute());
          }
          changed = true;
        }
      }
    }
  }

  private static Map<String, Map<String, OverrideValue>> propagateOverrides(
    final String currentFqcn,
    final ResolvedNode resolved,
    final Map<String, Map<String, OverrideValue>> incomingOverrides
  ) {
    final Map<String, Map<String, OverrideValue>> next = new HashMap<>();
    for (final Map.Entry<String, Map<String, OverrideValue>> entry : incomingOverrides.entrySet()) {
      next.put(entry.getKey(), new LinkedHashMap<>(entry.getValue()));
    }

    for (final AliasSpec alias : resolved.aliases()) {
      if (currentFqcn.equals(alias.targetAnnotation())) {
        continue;
      }
      if (!resolved.effectiveValues().containsKey(alias.sourceAttribute())) {
        continue;
      }
      final Object value = resolved.effectiveValues().get(alias.sourceAttribute());
      final boolean explicit = resolved.explicitlySet().contains(alias.sourceAttribute());
      final Map<String, OverrideValue> targetMap = next.computeIfAbsent(
        alias.targetAnnotation(),
        ignored -> new LinkedHashMap<>()
      );
      // Closer ancestors already stored in incomingOverrides take precedence.
      targetMap.putIfAbsent(alias.targetAttribute(), new OverrideValue(value, explicit));
    }

    return next;
  }

  private static AliasSpec readAliasFor(
    final ExecutableElement method,
    final String ownerFqcn,
    final String sourceAttr
  ) {
    final AnnotationMirror aliasMirror = Mirrors.of(method, AliasFor.class);
    if (aliasMirror != null) {
      final Object annotationVal = Mirrors.memberValue(aliasMirror, "annotation");
      String targetAnnotation = ownerFqcn;
      if (annotationVal instanceof final DeclaredType declared
        && declared.asElement() instanceof final TypeElement targetType) {
        final String targetFqcn = qualifiedNameOf(targetType);
        if (!targetFqcn.isEmpty() && !ANNOTATION_BASE.equals(targetFqcn)) {
          targetAnnotation = targetFqcn;
        }
      }
      final String attr = Mirrors.string(aliasMirror, "attribute", "");
      final String value = Mirrors.string(aliasMirror, "value", "");
      final String targetAttr = !attr.isEmpty() ? attr : (!value.isEmpty() ? value : sourceAttr);
      return new AliasSpec(sourceAttr, targetAnnotation, targetAttr);
    }

    final AliasFor direct = method.getAnnotation(AliasFor.class);
    if (direct != null) {
      String targetAnnotation = ownerFqcn;
      try {
        final Class<? extends Annotation> targetClass = direct.annotation();
        if (targetClass != null && targetClass != Annotation.class) {
          targetAnnotation = targetClass.getCanonicalName();
        }
      } catch (final javax.lang.model.type.MirroredTypeException mirrored) {
        if (mirrored.getTypeMirror() instanceof final DeclaredType declared
          && declared.asElement() instanceof final TypeElement targetType) {
          final String targetFqcn = qualifiedNameOf(targetType);
          if (!targetFqcn.isEmpty() && !ANNOTATION_BASE.equals(targetFqcn)) {
            targetAnnotation = targetFqcn;
          }
        }
      }
      final String attr = direct.attribute();
      final String value = direct.value();
      final String targetAttr = !attr.isEmpty() ? attr : (!value.isEmpty() ? value : sourceAttr);
      return new AliasSpec(sourceAttr, targetAnnotation, targetAttr);
    }
    return null;
  }

  private static List<AnnotationMirror> unwrapRepeatableContainer(
    final TypeElement containerType,
    final Map<String, Object> effectiveValues
  ) {
    if (containerType == null) {
      return List.of();
    }
    final Object valueObj = effectiveValues.get("value");
    if (!(valueObj instanceof final List<?> list) || list.isEmpty()) {
      return List.of();
    }

    ExecutableElement valueMethod = null;
    final List<? extends Element> enclosed = containerType.getEnclosedElements();
    if (enclosed == null) {
      return List.of();
    }
    for (final Element member : enclosed) {
      if (member.getKind() == ElementKind.METHOD
        && member instanceof final ExecutableElement method
        && method.getSimpleName().contentEquals("value")) {
        valueMethod = method;
        break;
      }
    }
    if (valueMethod == null || !(valueMethod.getReturnType() instanceof final ArrayType arrayType)) {
      return List.of();
    }
    if (!(arrayType.getComponentType() instanceof final DeclaredType componentDeclared)
      || !(componentDeclared.asElement() instanceof final TypeElement repeatedType)) {
      return List.of();
    }

    final AnnotationMirror repeatableMirror = Mirrors.of(repeatedType, Repeatable.class);
    if (repeatableMirror == null) {
      return List.of();
    }
    final Object declaredContainer = Mirrors.memberValue(repeatableMirror, "value");
    if (!(declaredContainer instanceof final DeclaredType containerDeclared)
      || !(containerDeclared.asElement() instanceof final TypeElement declaredContainerType)) {
      return List.of();
    }
    if (!qualifiedNameOf(containerType).equals(qualifiedNameOf(declaredContainerType))) {
      return List.of();
    }

    final List<AnnotationMirror> result = new ArrayList<>(list.size());
    for (final Object item : list) {
      final Object unwrapped = item instanceof final AnnotationValue av ? av.getValue() : item;
      if (unwrapped instanceof final AnnotationMirror repeatedMirror) {
        result.add(repeatedMirror);
      }
    }
    return result;
  }

  private static boolean isIgnorableMetaAnnotation(final String fqcn) {
    return fqcn.startsWith("java.lang.annotation.") || "kotlin.Metadata".equals(fqcn);
  }

  private static TypeElement asTypeElement(final AnnotationMirror mirror) {
    if (mirror == null || mirror.getAnnotationType() == null) {
      return null;
    }
    final Element element = mirror.getAnnotationType().asElement();
    return element instanceof final TypeElement typeElement ? typeElement : null;
  }

  private static String qualifiedNameOf(final TypeElement type) {
    if (type == null) {
      return "";
    }
    final Name name = type.getQualifiedName();
    return name == null ? "" : name.toString();
  }

  private record AliasSpec(String sourceAttribute, String targetAnnotation, String targetAttribute) {
  }

  private record OverrideValue(Object value, boolean explicit) {
  }

  private record ResolvedNode(
    Map<String, Object> effectiveValues,
    Set<String> explicitlySet,
    List<AliasSpec> aliases
  ) {
  }
}
