package cc.asylum.iridium.codegen.bean;

import cc.asylum.iridium.codegen.Processing;

import javax.lang.model.element.Element;
import java.util.List;

/**
 * Immutable context passed to {@link BeanGenerationListener} implementations
 * after a {@code BeanRegistrarGenerated} class has been written.
 *
 * @param processing the annotation-processing environment
 * @param packageName the package of the generated registrar, or empty if in the default package
 * @param registrarFqcn the fully-qualified class name of the generated registrar
 * @param metadata the collected compile-time bean metadata
 * @param origins the originating elements for the generated registrar
 */
public record BeanGenerationContext(
    Processing processing,
    String packageName,
    String registrarFqcn,
    BeanMetadata metadata,
    List<Element> origins
) {

  /**
   * Creates a context with an immutable copy of the originating elements.
   */
  public BeanGenerationContext {
    origins = origins == null ? List.of() : List.copyOf(origins);
  }
}
