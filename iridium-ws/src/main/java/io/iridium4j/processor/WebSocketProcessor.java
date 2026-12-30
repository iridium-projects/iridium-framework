package io.iridium4j.processor;

import io.iridium4j.WSController;
import io.iridium4j.codegen.AggregatingProcessor;
import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.ServiceProvider;

import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.element.TypeElement;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Aggregating annotation processor that collects {@link WSController} types
 * (including composed stereotypes and nested static controllers) across all
 * processing rounds and generates a single
 * {@link io.iridium4j.ws.WebSocketRegistrar}.
 */
@ServiceProvider
public final class WebSocketProcessor extends AggregatingProcessor {

  private final Set<TypeElement> controllers = new LinkedHashSet<>();
  private final Set<TypeElement> roots = new LinkedHashSet<>();

  @Override
  public synchronized void init(final ProcessingEnvironment processingEnv) {
    super.init(processingEnv);
    this.controllers.clear();
    this.roots.clear();
  }

  /**
   * Returns the wildcard annotation pattern so composed {@link WSController}
   * stereotypes and nested static controllers are discovered across rounds.
   *
   * @return a set containing {@code "*"}
   */
  @Override
  public Set<String> getSupportedAnnotationTypes() {
    return Set.of("*");
  }

  @Override
  protected void collect(final Processing processing) {
    WebSocketModel.collectRound(processing, this.controllers, this.roots);
    for (final TypeElement root : this.roots) {
      this.addOrigin(root);
    }
  }

  @Override
  protected void write(final Processing processing) {
    WebSocketModel.emit(processing, this.controllers, this.roots);
  }
}
