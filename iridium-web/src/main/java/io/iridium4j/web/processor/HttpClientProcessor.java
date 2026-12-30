package io.iridium4j.web.processor;

import io.iridium4j.codegen.IsolatingTypeProcessor;
import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.ServiceProvider;
import io.iridium4j.codegen.model.MergedAnnotation;
import io.iridium4j.web.http.HttpClient;
import io.iridium4j.web.processor.client.HttpClientModel;

import javax.lang.model.element.ElementKind;
import javax.lang.model.element.TypeElement;
import java.lang.annotation.Annotation;

/**
 * Isolating annotation processor that generates client implementations for
 * {@link HttpClient} interfaces (including composed {@code @HttpClient}
 * stereotypes).
 */
@ServiceProvider(isolating = true)
public final class HttpClientProcessor extends IsolatingTypeProcessor {

  @Override
  protected Class<? extends Annotation> triggerAnnotation() {
    return HttpClient.class;
  }

  @Override
  protected ElementKind[] supportedKinds() {
    return new ElementKind[] { ElementKind.INTERFACE };
  }

  @Override
  protected void processType(
    final Processing processing,
    final TypeElement type,
    final MergedAnnotation annotation
  ) {
    HttpClientModel.generate(type, annotation, processing);
  }
}
