package io.iridium4j.web.processor;

import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.Processor;
import io.iridium4j.codegen.ServiceProvider;
import io.iridium4j.web.controller.RestController;
import io.iridium4j.web.processor.route.WebModel;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Annotation processor that generates route registration for
 * {@link RestController} types and middleware beans.
 */
@ServiceProvider
public final class WebProcessor extends Processor {

  private final Map<String, String> claimedRoutes = new LinkedHashMap<>();

  /**
   * Returns the wildcard annotation pattern so custom {@code @Register}
   * stereotypes and {@code @Bean} middleware factories are always discovered.
   *
   * @return a set containing {@code "*"}
   */
  @Override
  public Set<String> getSupportedAnnotationTypes() {
    return Set.of("*");
  }

  /**
   * Delegates route and middleware generation to {@link WebModel}, tracking
   * claimed canonical route signatures across processing rounds.
   *
   * @param processing the annotation-processing context
   */
  @Override
  protected void process(final Processing processing) {
    WebModel.generate(processing, this.claimedRoutes);
  }
}
