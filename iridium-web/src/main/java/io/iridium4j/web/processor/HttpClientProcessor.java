package io.iridium4j.web.processor;

import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.Processor;
import io.iridium4j.codegen.ServiceProvider;
import io.iridium4j.web.processor.client.HttpClientModel;
import io.iridium4j.web.http.HttpClient;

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
