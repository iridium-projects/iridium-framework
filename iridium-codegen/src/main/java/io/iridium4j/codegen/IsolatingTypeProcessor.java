package io.iridium4j.codegen;

import io.iridium4j.codegen.model.Elements;
import io.iridium4j.codegen.model.MergedAnnotation;
import io.iridium4j.codegen.model.MergedAnnotations;

import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.Name;
import javax.lang.model.element.TypeElement;
import java.lang.annotation.Annotation;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

/**
 * Base class for isolating per-type annotation processors that discover types
 * carrying a trigger annotation (directly or via composed meta-annotations),
 * deduplicate across rounds, and generate one output unit per matched type.
 */
public abstract class IsolatingTypeProcessor extends Processor {

  private final Set<String> processed = new LinkedHashSet<>();

  @Override
  public synchronized void init(final ProcessingEnvironment processingEnv) {
    super.init(processingEnv);
    this.processed.clear();
  }

  @Override
  public Set<String> getSupportedAnnotationTypes() {
    return Set.of("*");
  }

  /**
   * Returns the trigger annotation searched transitively on candidate types.
   *
   * @return the trigger annotation class
   */
  protected abstract Class<? extends Annotation> triggerAnnotation();

  /**
   * Returns the element kinds scanned for {@link #triggerAnnotation()}.
   * Defaults to classes, records, and interfaces.
   *
   * @return accepted element kinds
   */
  protected ElementKind[] supportedKinds() {
    return new ElementKind[] { ElementKind.CLASS, ElementKind.RECORD, ElementKind.INTERFACE };
  }

  /**
   * Handles a single discovered type carrying {@link #triggerAnnotation()}.
   *
   * @param processing the current processing context
   * @param type       the matched type element
   * @param annotation the merged trigger annotation
   */
  protected abstract void processType(
    final Processing processing,
    final TypeElement type,
    final MergedAnnotation annotation
  );

  @Override
  protected final void process(final Processing processing) {
    final Class<? extends Annotation> trigger = this.triggerAnnotation();
    for (final TypeElement type : Elements.allTypes(processing.round(), this.supportedKinds())) {
      final Name qualified = type.getQualifiedName();
      if (qualified == null) {
        continue;
      }
      final String fqcn = qualified.toString();
      if (this.processed.contains(fqcn)) {
        continue;
      }
      final Optional<MergedAnnotation> matched = MergedAnnotations.from(processing, type).get(trigger);
      if (matched.isPresent() && this.processed.add(fqcn)) {
        this.processType(processing, type, matched.get());
      }
    }
  }
}
