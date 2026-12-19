package cc.asylum.iridium.web.processor;

import cc.asylum.iridium.codegen.Processing;
import cc.asylum.iridium.codegen.Processor;
import cc.asylum.iridium.codegen.ServiceProvider;
import cc.asylum.iridium.web.processor.route.WebModel;
import cc.asylum.iridium.core.component.Component;
import cc.asylum.iridium.web.controller.RestController;

import java.util.Set;

/**
 * Annotation processor that generates route registration for
 * {@link RestController} types and middleware components.
 */
@ServiceProvider
public final class WebProcessor extends Processor {

  /**
   * @return the supported annotation types, {@link RestController} and
   *     {@link Component}
   */
  @Override
  public Set<String> getSupportedAnnotationTypes() {
    return Set.of(RestController.class.getCanonicalName(), Component.class.getCanonicalName());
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
