package cc.asylum.iridium.processor;

import cc.asylum.iridium.WSController;
import cc.asylum.iridium.codegen.Processing;
import cc.asylum.iridium.codegen.Processor;
import cc.asylum.iridium.codegen.ServiceProvider;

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
