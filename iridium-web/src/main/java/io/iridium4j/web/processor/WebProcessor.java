package io.iridium4j.web.processor;

import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.Processor;
import io.iridium4j.codegen.ServiceProvider;
import io.iridium4j.core.component.Middleware;
import io.iridium4j.web.processor.route.WebModel;
import io.iridium4j.core.component.Component;
import io.iridium4j.web.controller.RestController;

import java.util.Set;

/**
 * Annotation processor that generates route registration for
 * {@link RestController} types and middleware components.
 */
@ServiceProvider
public final class WebProcessor extends Processor {

  /**
   * @return the supported annotation types, {@link RestController},
   *     {@link Component}, and {@link Middleware}
   */
  @Override
  public Set<String> getSupportedAnnotationTypes() {
    return Set.of(
      RestController.class.getCanonicalName(),
      Component.class.getCanonicalName(),
      Middleware.class.getCanonicalName()
    );
  }

  /**
   * Delegates route generation to {@link WebModel}.
   *
   * @param processing the annotation-processing context
   */
  @Override
  protected void process(final Processing processing) {
    WebModel.generate(processing);
  }
}
