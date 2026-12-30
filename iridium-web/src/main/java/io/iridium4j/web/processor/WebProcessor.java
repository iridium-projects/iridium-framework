package io.iridium4j.web.processor;

import io.iridium4j.codegen.AggregatingProcessor;
import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.ServiceProvider;
import io.iridium4j.web.controller.RestController;
import io.iridium4j.web.processor.route.WebModel;

import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Aggregating annotation processor that collects {@link RestController} types
 * and middleware beans across all processing rounds and emits a single
 * {@link io.iridium4j.web.webserver.WebRegistrar}.
 */
@ServiceProvider
public final class WebProcessor extends AggregatingProcessor {

  private final Set<TypeElement> controllers = new LinkedHashSet<>();
  private final Set<TypeElement> typeMiddlewares = new LinkedHashSet<>();
  private final Set<ExecutableElement> beanMiddlewares = new LinkedHashSet<>();
  private final Set<TypeElement> roots = new LinkedHashSet<>();

  @Override
  public synchronized void init(final ProcessingEnvironment processingEnv) {
    super.init(processingEnv);
    this.controllers.clear();
    this.typeMiddlewares.clear();
    this.beanMiddlewares.clear();
    this.roots.clear();
  }

  /**
   * Returns the wildcard annotation pattern so custom {@code @Register} and
   * composed {@code @RestController} stereotypes as well as {@code @Bean}
   * middleware factories are always discovered across rounds.
   *
   * @return a set containing {@code "*"}
   */
  @Override
  public Set<String> getSupportedAnnotationTypes() {
    return Set.of("*");
  }

  @Override
  protected void collect(final Processing processing) {
    WebModel.collectRound(
      processing,
      this.controllers,
      this.typeMiddlewares,
      this.beanMiddlewares,
      this.roots
    );
    for (final TypeElement root : this.roots) {
      this.addOrigin(root);
    }
  }

  @Override
  protected void write(final Processing processing) {
    WebModel.emit(
      processing,
      this.controllers,
      this.typeMiddlewares,
      this.beanMiddlewares,
      this.roots,
      new LinkedHashMap<>()
    );
  }
}
