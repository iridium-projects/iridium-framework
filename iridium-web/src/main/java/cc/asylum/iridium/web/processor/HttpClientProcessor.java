package cc.asylum.iridium.web.processor;

import cc.asylum.iridium.codegen.Processing;
import cc.asylum.iridium.codegen.Processor;
import cc.asylum.iridium.codegen.ServiceProvider;
import cc.asylum.iridium.web.processor.client.HttpClientModel;
import cc.asylum.iridium.web.http.HttpClient;

import java.util.Set;

/**
 * Annotation processor that generates client implementations for
 * {@link HttpClient} interfaces.
 */
@ServiceProvider(isolating = true)
public final class HttpClientProcessor extends Processor {

  /**
   * @return the supported annotation type, {@link HttpClient}
   */
  @Override
  public Set<String> getSupportedAnnotationTypes() {
    return Set.of(HttpClient.class.getCanonicalName());
  }

  /**
   * Delegates client generation to {@link HttpClientModel}.
   *
   * @param processing the annotation-processing context
   */
  @Override
  protected void process(final Processing processing) {
    HttpClientModel.generate(processing);
  }
}
