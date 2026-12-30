package io.iridium4j.web.processor.client;

import io.iridium4j.codegen.code.Blocks;
import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.codegen.code.Types;
import io.iridium4j.codegen.model.Diagnostics;
import io.iridium4j.codegen.model.MergedAnnotation;
import io.iridium4j.codegen.model.MergedAnnotations;
import io.iridium4j.codegen.model.Mirrors;
import io.iridium4j.codegen.model.TypeMirrors;
import io.iridium4j.core.annotation.Internal;
import io.iridium4j.core.util.StringUtils;
import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.forgery.model.TypeRef;
import io.iridium4j.forgery.stmt.Stmt;
import io.iridium4j.web.controller.parameter.BindingSource;
import io.iridium4j.web.controller.parameter.RequestBinding;
import io.iridium4j.web.http.RequestMapping;
import io.iridium4j.web.http.RequestMethod;

import javax.annotation.processing.Messager;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.Elements;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Emits generated client method implementations from {@link RequestMapping}
 * annotated interface methods.
 */
@Internal
public final class ClientMethod {

  private static final TypeRef HEADER_MAP = Types.parameterized(
    Map.class,
    Types.of(String.class),
    Types.list(Types.of(String.class))
  );

  private final javax.lang.model.util.Types types;
  private final Elements elements;
  private final Messager messager;

  /**
   * Creates a client method emitter.
   *
   * @param types    the annotation-processing type utilities
   * @param elements the annotation-processing element utilities
   * @param messager the diagnostic messager
   */
  public ClientMethod(final javax.lang.model.util.Types types, final Elements elements, final Messager messager) {
    this.types = types;
    this.elements = elements;
    this.messager = messager;
  }

  /**
   * Emits a generated implementation for one client method.
   *
   * @param method  the interface method
   * @param mapping its {@link RequestMapping} annotation
   * @param url     the client base URL
   * @return the generated method, or {@code null} when the method is invalid
   */
  public GeneratedMethod emit(final ExecutableElement method, final AnnotationMirror mapping, final String url) {
    final String path = Mirrors.string(mapping, "value", "");
    final String httpMethod = this.methodName(mapping);
    final String contentType = this.contentType(mapping);
    return this.emit(method, httpMethod, path, contentType, url, true);
  }

  /**
   * Emits a generated implementation for one client method from resolved
   * HTTP mapping metadata (either {@link RequestMapping} or a verb annotation
   * such as {@code @GET}/{@code @POST}).
   *
   * @param method                the interface method
   * @param httpMethod            the HTTP verb name (e.g. {@code "GET"})
   * @param path                  the request path template
   * @param contentType           the declared request content type (may be empty)
   * @param url                   the client base URL (may contain {@code ${...}} placeholders)
   * @param requireNonEmptyPath   whether an empty path is an error
   * @return the generated method, or {@code null} when the method is invalid
   */
  public GeneratedMethod emit(
    final ExecutableElement method,
    final String httpMethod,
    final String path,
    final String contentType,
    final String url,
    final boolean requireNonEmptyPath
  ) {
    if (requireNonEmptyPath && path.isEmpty()) {
      Diagnostics.error(this.messager, method, "@RequestMapping value must not be empty");
      return null;
    }

    if (this.hasInvalidPathCharacters(path)) {
      Diagnostics.error(
        this.messager,
        method,
        "@RequestMapping value must not contain whitespace or control characters"
      );
      return null;
    }

    VariableElement body = null;
    final List<String> query = new ArrayList<>();
    final List<String> pathArgs = new ArrayList<>();
    final List<String> headerArgs = new ArrayList<>();
    final List<String> cookieArgs = new ArrayList<>();
    final List<VariableElement> parameters = new ArrayList<>(method.getParameters());
    for (final VariableElement parameter : parameters) {
      final String param = parameter.getSimpleName().toString();
      final BindingSource source = this.source(parameter);
      if (source == BindingSource.BODY) {
        if (body != null) {
          Diagnostics.error(this.messager, method, "only one request body parameter is allowed");
          return null;
        }
        body = parameter;
        continue;
      }

      final String binding = this.bindingName(parameter, param);
      switch (source) {
        case PATH -> {
          pathArgs.add(binding);
          pathArgs.add(param);
        }
        case HEADER -> {
          headerArgs.add(binding);
          headerArgs.add(param);
        }
        case COOKIE -> {
          cookieArgs.add(binding);
          cookieArgs.add(param);
        }
        default -> {
          query.add(binding);
          query.add(param);
        }
      }
    }

    final Expr pathExpr = ClientPath.expression(path, pathArgs, query);
    final List<Stmt> statements = this.exchange(httpMethod, contentType, url, pathExpr, headerArgs, cookieArgs, body);
    final Stmt returned = this.returning(method.getReturnType());
    if (returned != null) {
      statements.add(returned);
    }

    return new GeneratedMethod(method.getSimpleName().toString(), builder -> {
      builder.public_().overrides();
      builder.returns(Types.of(method.getReturnType()));
      for (final TypeMirror thrown : method.getThrownTypes()) {
        builder.throws_(Types.of(thrown));
      }

      for (final VariableElement parameter : parameters) {
        builder.parameter(Types.of(parameter.asType()), parameter.getSimpleName().toString());
      }

      builder.body(block -> Blocks.addAll(block, statements));
    });
  }

  private boolean hasInvalidPathCharacters(final String path) {
    for (int i = 0; i < path.length(); i++) {
      final char ch = path.charAt(i);
      if (ch <= 0x20 || ch == 0x7F) {
        return true;
      }
    }
    return false;
  }

  private List<Stmt> exchange(
    final String httpMethod,
    final String contentType,
    final String url,
    final Expr path,
    final List<String> headerArgs,
    final List<String> cookieArgs,
    final VariableElement body
  ) {
    final List<Stmt> statements = new ArrayList<>();
    final Expr method = Exprs.lit(httpMethod);
    final boolean hasHeaders = !headerArgs.isEmpty() || !cookieArgs.isEmpty();

    if (hasHeaders) {
      statements.add(Blocks.declare(HEADER_MAP, "_headers", Exprs.invokeStatic(ClientPath.CLIENTS, "newHeaders")));
      for (int i = 0; i < headerArgs.size(); i += 2) {
        statements.add(Blocks.expr(Exprs.invokeStatic(
          ClientPath.CLIENTS,
          "addHeader",
          Exprs.name("_headers"),
          Expr.lit(headerArgs.get(i)),
          Exprs.name(headerArgs.get(i + 1))
        )));
      }
      for (int i = 0; i < cookieArgs.size(); i += 2) {
        statements.add(Blocks.expr(Exprs.invokeStatic(
          ClientPath.CLIENTS,
          "addCookie",
          Exprs.name("_headers"),
          Expr.lit(cookieArgs.get(i)),
          Exprs.name(cookieArgs.get(i + 1))
        )));
      }
    }

    if (body == null) {
      final Expr call = hasHeaders
        ? Exprs.invokeStatic(
          ClientPath.CLIENTS,
          "exchange",
          Expr.lit(url),
          method,
          path,
          Exprs.name("_headers"),
          Exprs.lit(contentType),
          Expr.nil()
        )
        : Exprs.invokeStatic(
          ClientPath.CLIENTS,
          "exchange",
          Expr.lit(url),
          method,
          path,
          Exprs.lit(contentType),
          Expr.nil()
        );
      statements.add(Blocks.declare(byte[].class, "_body", call));
      return statements;
    }

    final Expr bodyName = Exprs.name(body.getSimpleName().toString());
    statements.add(Blocks.declare(
      String.class,
      "_contentType",
      Exprs.invokeStatic(ClientPath.CLIENTS, "contentTypeOf", Exprs.lit(contentType), bodyName)
    ));
    statements.add(Blocks.declare(
      byte[].class,
      "_encoded",
      Exprs.invokeStatic(ClientPath.CLIENTS, "bytes", bodyName)
    ));

    final Expr call = hasHeaders
      ? Exprs.invokeStatic(
        ClientPath.CLIENTS,
        "exchange",
        Expr.lit(url),
        method,
        path,
        Exprs.name("_headers"),
        Exprs.name("_contentType"),
        Exprs.name("_encoded")
      )
      : Exprs.invokeStatic(
        ClientPath.CLIENTS,
        "exchange",
        Expr.lit(url),
        method,
        path,
        Exprs.name("_contentType"),
        Exprs.name("_encoded")
      );
    statements.add(Blocks.declare(byte[].class, "_body", call));

    return statements;
  }

  private Stmt returning(final TypeMirror type) {
    if (type.getKind() == TypeKind.VOID) {
      return null;
    }

    if (type.getKind() == TypeKind.ARRAY && "byte[]".equals(type.toString())) {
      return Blocks.ret(Exprs.name("_body"));
    }

    if (TypeMirrors.isString(this.types, type)) {
      return Blocks.ret(Exprs.invokeStatic(ClientPath.CLIENTS, "text", Exprs.name("_body")));
    }

    final TypeMirror erased = type.getKind().isPrimitive()
      ? this.types.boxedClass(this.types.getPrimitiveType(type.getKind())).asType()
      : this.types.erasure(type);

    return Blocks.ret(Exprs.invokeStatic(
      ClientPath.CLIENTS,
      "json",
      Exprs.name("_body"),
      Exprs.classLit(Types.of(erased))
    ));
  }

  private BindingSource source(final VariableElement parameter) {
    final Optional<MergedAnnotation> mergedBinding = MergedAnnotations.from(this.elements, parameter).get(RequestBinding.class);
    if (mergedBinding.isPresent()) {
      return mergedBinding.get().enumValue("value", BindingSource.class).orElse(BindingSource.QUERY);
    }

    final AnnotationMirror mirror = Mirrors.withMeta(parameter, RequestBinding.class);
    if (mirror == null) {
      return BindingSource.QUERY;
    }

    final RequestBinding binding = mirror.getAnnotationType().asElement().getAnnotation(RequestBinding.class);
    return binding == null ? BindingSource.QUERY : binding.value();
  }

  private String bindingName(final VariableElement parameter, final String fallback) {
    final Optional<MergedAnnotation> mergedBinding = MergedAnnotations.from(this.elements, parameter).get(RequestBinding.class);
    if (mergedBinding.isPresent()) {
      final MergedAnnotation source = mergedBinding.get().metaSource();
      final String value = source != null ? source.string("value", "") : "";
      return value.isEmpty() ? fallback : value;
    }

    final AnnotationMirror mirror = Mirrors.withMeta(parameter, RequestBinding.class);
    final String value = Mirrors.string(mirror, "value", "");
    return value.isEmpty() ? fallback : value;
  }

  private String methodName(final AnnotationMirror mapping) {
    final Object value = Mirrors.member(this.elements, mapping, "method");
    if (value == null) {
      return RequestMethod.GET.name();
    }

    return StringUtils.simpleName(value.toString());
  }

  private String contentType(final AnnotationMirror mapping) {
    return Mirrors.string(mapping, "contentType", "");
  }
}
