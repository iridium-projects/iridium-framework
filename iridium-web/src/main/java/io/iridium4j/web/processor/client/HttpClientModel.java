package io.iridium4j.web.processor.client;

import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.code.Types;
import io.iridium4j.codegen.model.Diagnostics;
import io.iridium4j.codegen.model.Elements;
import io.iridium4j.codegen.model.MergedAnnotation;
import io.iridium4j.codegen.model.MergedAnnotations;
import io.iridium4j.codegen.model.Mirrors;
import io.iridium4j.codegen.write.SourceWriter;
import io.iridium4j.core.util.StringUtils;
import io.iridium4j.web.controller.mapping.HttpMapping;
import io.iridium4j.web.http.HttpClient;
import io.iridium4j.web.http.RequestMapping;
import io.iridium4j.web.http.RequestMethod;

import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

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
    final Set<TypeElement> clients = new LinkedHashSet<>();

    for (final TypeElement client : Elements.annotatedTypes(processing.round(), HttpClient.class, ElementKind.INTERFACE)) {
      clients.add(client);
    }
    for (final TypeElement candidate : Elements.allTypes(processing.round(), ElementKind.INTERFACE)) {
      if (MergedAnnotations.from(processing, candidate).isPresent(HttpClient.class)
        || Mirrors.of(candidate, HttpClient.class) != null) {
        clients.add(candidate);
      }
    }

    for (final TypeElement client : clients) {
      final MergedAnnotation merged = MergedAnnotations.from(processing, client).get(HttpClient.class).orElse(null);
      generate(client, merged, writer, processing);
    }
  }

  /**
   * Generates a {@code <Name>Client} class for a single discovered
   * {@link HttpClient} interface.
   *
   * @param client     the client interface type
   * @param annotation the merged {@link HttpClient} annotation (may be {@code null})
   * @param processing the annotation-processing context
   */
  public static void generate(
    final TypeElement client,
    final MergedAnnotation annotation,
    final Processing processing
  ) {
    final ClientMethod writer = new ClientMethod(processing.types(), processing.elements(), processing.messager());
    generate(client, annotation, writer, processing);
  }

  private static void generate(
    final TypeElement client,
    final MergedAnnotation annotation,
    final ClientMethod writer,
    final Processing processing
  ) {
    final String url = resolveUrl(client, annotation);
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

      final GeneratedMethod generated = emitMethod(method, url, writer, processing);
      if (generated == null) {
        continue;
      }

      methods.add(generated);
    }

    if (methods.isEmpty()) {
      return;
    }

    SourceWriter.writeJava(
      processing,
      Elements.packageOf(processing.elements(), client),
      client.getSimpleName() + "Client",
      "iridium-web",
      type -> {
        type.implements_(Types.of(client));
        for (final GeneratedMethod method : methods) {
          type.method(method.name(), method.configure());
        }
      },
      client
    );
  }

  private static String resolveUrl(final TypeElement client, final MergedAnnotation annotation) {
    if (annotation != null) {
      return annotation.string("url", "");
    }
    final AnnotationMirror mirror = Mirrors.of(client, HttpClient.class);
    return Mirrors.string(mirror, "url", "");
  }

  private static GeneratedMethod emitMethod(
    final ExecutableElement method,
    final String url,
    final ClientMethod writer,
    final Processing processing
  ) {
    final MergedAnnotations merged = MergedAnnotations.from(processing, method);
    final Optional<MergedAnnotation> requestMapping = merged.get(RequestMapping.class);
    if (requestMapping.isPresent()) {
      final MergedAnnotation rm = requestMapping.get();
      final String path = rm.string("value", "");
      final String contentType = rm.string("contentType", "");
      final String httpMethod = rm.enumName("method")
        .map(StringUtils::simpleName)
        .orElse(RequestMethod.GET.name());
      return writer.emit(method, httpMethod, path, contentType, url, true);
    }

    final AnnotationMirror directMapping = Mirrors.of(method, RequestMapping.class);
    if (directMapping != null) {
      return writer.emit(method, directMapping, url);
    }

    final Optional<MergedAnnotation> httpMapping = merged.get(HttpMapping.class);
    if (httpMapping.isPresent()) {
      final String httpMethod = httpMapping.get().string("method", RequestMethod.GET.name());
      final MergedAnnotation source = httpMapping.get().metaSource();
      final String rawPath = source != null ? source.string("value", "") : "";
      final String path = rawPath.isEmpty() ? "/" : rawPath;
      return writer.emit(method, httpMethod, path, "", url, false);
    }

    final HttpMapping fallbackMapping = Mirrors.meta(method, HttpMapping.class);
    if (fallbackMapping != null) {
      final AnnotationMirror mirror = Mirrors.withMeta(method, HttpMapping.class);
      final String rawPath = Mirrors.string(mirror, "value", "");
      final String path = rawPath.isEmpty() ? "/" : rawPath;
      return writer.emit(method, fallbackMapping.method(), path, "", url, false);
    }

    Diagnostics.error(processing.messager(), method, "@HttpClient methods require @RequestMapping or an @HttpMapping annotation");
    return null;
  }
}
