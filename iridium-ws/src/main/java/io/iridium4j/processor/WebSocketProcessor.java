package io.iridium4j.processor;

import io.iridium4j.WSController;
import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.Processor;
import io.iridium4j.codegen.ServiceProvider;

import java.util.Set;

/**
 * Annotation processor that generates WebSocket endpoint registrations for
 * {@link WSController}-annotated types.
 */
@ServiceProvider
public final class WebSocketProcessor extends Processor {

  /**
   * Restricts processing to {@link WSController}.
   *
   * @return the supported annotation type names
   */
  @Override
  public Set<String> getSupportedAnnotationTypes() {
    return Set.of(WSController.class.getCanonicalName());
  }

  /**
   * Delegates generation to {@link WebSocketModel}.
   *
   * @param processing the current processing context
   */
  @Override
  protected void process(final Processing processing) {
    WebSocketModel.generate(processing);
  }
}
