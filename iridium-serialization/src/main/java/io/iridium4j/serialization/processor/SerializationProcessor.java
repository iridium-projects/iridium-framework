package io.iridium4j.serialization.processor;

import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.Processor;
import io.iridium4j.codegen.ServiceProvider;
import io.iridium4j.codegen.model.Diagnostics;
import io.iridium4j.codegen.model.Elements;
import io.iridium4j.core.util.ServiceUtils;
import io.iridium4j.serialization.Serializable;
import io.iridium4j.serialization.codegen.SerializationContributor;
import io.iridium4j.serialization.codegen.SerializationTargetModel;

import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.TypeElement;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Annotation processor that generates {@link
 * io.iridium4j.serialization.SerializationTarget} implementations for
 * {@link Serializable} types and delegates format handling to discovered
 * {@link SerializationContributor}s.
 */
@ServiceProvider
public final class SerializationProcessor extends Processor {

  private final Set<String> processed = new LinkedHashSet<>();
  private List<SerializationContributor> contributors;

  /**
   * Returns the {@link Serializable} annotation name.
   *
   * @return the supported annotation types
   */
  @Override
  public Set<String> getSupportedAnnotationTypes() {
    return Set.of(Serializable.class.getCanonicalName());
  }

  /**
   * Processes all serializable types in the current round.
   *
   * @param processing the current processing context
   */
  @Override
  protected void process(final Processing processing) {
    final Set<TypeElement> types = new LinkedHashSet<>();
    for (final Element element : processing.round().getElementsAnnotatedWith(Serializable.class)) {
      if (element instanceof final TypeElement type
        && (type.getKind() == ElementKind.CLASS || type.getKind() == ElementKind.RECORD)) {
        types.add(type);
      }
    }

    if (types.isEmpty()) {
      return;
    }

    final SerializationWriter writer = new SerializationWriter(processing.messager());
    for (final TypeElement type : types) {
      final Serializable annotation = type.getAnnotation(Serializable.class);
      if (annotation == null) {
        continue;
      }

      final Set<Serializable.Format> formats = new LinkedHashSet<>(List.of(annotation.value()));
      if (formats.isEmpty()) {
        Diagnostics.error(processing.messager(), type, "@Serializable must select at least one format");
        continue;
      }

      for (final Serializable.Format format : formats) {
        if (!this.processed.add(type.getQualifiedName() + "#" + format)) {
          continue;
        }

        final String formatPkg = Elements.generatedPackageForType(
          processing,
          type,
          "serialization." + format.name().toLowerCase(Locale.ROOT)
        );
        if (!writer.write(processing.filer(), formatPkg, type, format)) {
          continue;
        }

        final List<SerializationContributor> matching = this.matching(format);
        if (matching.isEmpty()) {
          Diagnostics.error(
            processing.messager(),
            type,
            "no serialization contributor for format " + format
              + "; add the matching iridium format component"
          );
          continue;
        }

        final SerializationTargetModel model = new SerializationTargetModel(
          type,
          type.asType(),
          format,
          formatPkg,
          SerializationWriter.targetName(type, format)
        );

        for (final SerializationContributor contributor : matching) {
          contributor.contribute(processing, model);
        }
      }
    }
  }

  /**
   * Notifies contributors after the final round.
   *
   * @param processing the current processing context
   */
  @Override
  protected void finish(final Processing processing) {
    if (this.contributors == null) {
      return;
    }

    for (final SerializationContributor contributor : this.contributors) {
      contributor.finish(processing);
    }
  }

  private List<SerializationContributor> matching(final Serializable.Format format) {
    return this.contributors().stream()
      .filter(contributor -> contributor.formats().contains(format))
      .toList();
  }

  private List<SerializationContributor> contributors() {
    if (this.contributors == null) {
      this.contributors = ServiceUtils.loadAll(SerializationContributor.class, SerializationContributor.class.getClassLoader());
    }

    return this.contributors;
  }
}
