package cc.asylum.iridium.serialization.processor;

import cc.asylum.iridium.codegen.Processing;
import cc.asylum.iridium.codegen.Processor;
import cc.asylum.iridium.codegen.ServiceProvider;
import cc.asylum.iridium.codegen.model.Diagnostics;
import cc.asylum.iridium.codegen.model.Elements;
import cc.asylum.iridium.serialization.Serializable;
import cc.asylum.iridium.serialization.codegen.SerializationContributor;
import cc.asylum.iridium.serialization.codegen.SerializationTargetModel;

import javax.lang.model.element.ElementKind;
import javax.lang.model.element.TypeElement;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.ServiceLoader;
import java.util.Set;

/**
 * Annotation processor that generates {@link
 * cc.asylum.iridium.serialization.SerializationTarget} implementations for
 * {@link Serializable} types and delegates format handling to discovered
 * {@link SerializationContributor}s.
 */
@ServiceProvider
public final class SerializationProcessor extends Processor {

  private final Set<String> processed = new LinkedHashSet<>();
  private List<SerializationContributor> contributors;
  private String pkg;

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
    for (final TypeElement type : Elements.rootTypes(processing.round(), ElementKind.CLASS, ElementKind.RECORD)) {
      if (type.getAnnotation(Serializable.class) != null) {
        types.add(type);
      }
    }

    if (types.isEmpty()) {
      return;
    }

    if (pkg == null) {
      final List<TypeElement> roots = Elements.rootTypes(
          processing.round(), ElementKind.CLASS, ElementKind.RECORD, ElementKind.INTERFACE);
      pkg = Elements.generatedPackage(
          processing.elements(), roots.isEmpty() ? types : roots, "serialization");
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
        if (!processed.add(type.getQualifiedName() + "#" + format)) {
          continue;
        }

        final String formatPkg = pkg + "." + format.name().toLowerCase(Locale.ROOT);
        if (!writer.write(processing.filer(), formatPkg, type, format)) {
          continue;
        }

        final List<SerializationContributor> matching = matching(format);
        if (matching.isEmpty()) {
          Diagnostics.error(
              processing.messager(),
              type,
              "no serialization contributor for format " + format
                  + "; add the matching iridium format component");
          continue;
        }

        final SerializationTargetModel model = new SerializationTargetModel(
            type,
            type.asType(),
            format,
            formatPkg,
            SerializationWriter.targetName(type, format));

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
    if (contributors == null) {
      return;
    }

    for (final SerializationContributor contributor : contributors) {
      contributor.finish(processing);
    }
  }

  private List<SerializationContributor> matching(final Serializable.Format format) {
    return contributors().stream()
        .filter(contributor -> contributor.formats().contains(format))
        .toList();
  }

  private List<SerializationContributor> contributors() {
    if (contributors == null) {
      contributors = ServiceLoader.load(SerializationContributor.class, SerializationContributor.class.getClassLoader())
          .stream()
          .map(ServiceLoader.Provider::get)
          .toList();
    }

    return contributors;
  }
}
