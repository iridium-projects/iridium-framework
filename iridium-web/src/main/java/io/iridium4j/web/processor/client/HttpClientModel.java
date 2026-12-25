package io.iridium4j.web.processor.client;

import io.iridium4j.codegen.model.Diagnostics;
import io.iridium4j.codegen.model.Elements;
import io.iridium4j.codegen.model.Mirrors;
import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.write.SourceWriter;
import io.iridium4j.codegen.code.Types;
import io.iridium4j.web.http.HttpClient;
import io.iridium4j.web.http.RequestMapping;
import io.iridium4j.web.processor.client.ClientMethod;
import io.iridium4j.web.processor.client.GeneratedMethod;

import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import java.util.ArrayList;
import java.util.List;

/**
 * Generates client implementations for every {@link HttpClient} interface in
 * the current round.
 */
public final class HttpClientModel {

  private HttpClientModel() {
  }

  /**
   * Generates a {@code <Name>Client} class for each {@link HttpClient}
   * interface, reporting a diagnostic when an interface cannot be processed.
   *
   * @param processing the annotation-processing context
   */
  public static void generate(final Processing processing) {
    final ClientMethod writer = new ClientMethod(processing.types(), processing.elements(), processing.messager());
    for (final TypeElement client : Elements.annotatedTypes(processing.round(), HttpClient.class, ElementKind.INTERFACE)) {
      generate(client, writer, processing);
    }
  }

  private static void generate(
    final TypeElement client,
    final ClientMethod writer,
    final Processing processing
  ) {
    final AnnotationMirror mirror = Mirrors.of(client, HttpClient.class);
    final String url = Mirrors.string(mirror, "url", "");
    if (url.isEmpty()) {
      Diagnostics.error(processing.messager(), client, "@HttpClient url must not be empty");
      return;
    }

    final List<GeneratedMethod> methods = new ArrayList<>();
    for (final Element enclosed : client.getEnclosedElements()) {
      if (enclosed.getKind() != ElementKind.METHOD) {
        continue;
      }

      final ExecutableElement method = (ExecutableElement) enclosed;
      if (method.isDefault() || method.getModifiers().contains(Modifier.STATIC)) {
        continue;
      }

      final AnnotationMirror mapping = Mirrors.of(method, RequestMapping.class);
      if (mapping == null) {
        Diagnostics.error(processing.messager(), method, "@HttpClient methods require @RequestMapping");
        continue;
      }

      final GeneratedMethod generated = writer.emit(method, mapping, url);
      if (generated == null) {
        continue;
      }

      methods.add(generated);
    }

    if (methods.isEmpty()) {
      return;
    }

    SourceWriter.writeJava(
      processing.filer(),
      Elements.packageOf(processing.elements(), client),
      client.getSimpleName() + "Client",
      "iridium-web",
      type -> {
        type.implements_(Types.of(client));
        for (final GeneratedMethod method : methods) {
          type.method(method.name(), method.configure());
        }
      },
      client);
  }
}
