package io.iridium4j.web.processor.binding.convert;

import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.core.annotation.Internal;
import io.iridium4j.web.controller.Parameters;
import io.iridium4j.web.controller.parameter.BindingSource;
import io.iridium4j.web.response.Response;

/**
 * Builds expressions that read raw values from the generated handler's request
 * variable.
 */
@Internal
public final class RequestRead {

  /**
   * Expression referring to the request variable named {@code _request}.
   */
  public static final Expr REQUEST = Exprs.name("_request");

  private RequestRead() {
  }

  /**
   * Emits an expression reading a raw value from the given binding source.
   *
   * @param source the binding source
   * @param name the value name
   * @param fallback expression used when the value is absent
   * @return the read expression
   */
  public static Expr raw(final BindingSource source, final String name, final Expr fallback) {
    if (source == BindingSource.BODY) {
      return Exprs.invokeStatic(Parameters.class, "bodyBytes", REQUEST);
    }

    final String method = switch (source) {
      case PATH -> "pathVariable";
      case HEADER -> "header";
      case COOKIE -> "cookie";
      default -> "query";
    };

    return Exprs.invokeStatic(Parameters.class, method, REQUEST, Expr.lit(name), fallback);
  }

  /**
   * Emits an expression returning a {@code 400 Bad Request} response.
   *
   * @param body the response body expression
   * @return the response expression
   */
  public static Expr badRequest(final Expr body) {
    return Exprs.invokeStatic(Response.class, "badRequest").invoke("body", body);
  }

  /**
   * Emits an expression returning a {@code 415 Unsupported Media Type} response.
   *
   * @param body the response body expression
   * @return the response expression
   */
  public static Expr unsupportedMediaType(final Expr body) {
    return Exprs.invokeStatic(Response.class, "unsupportedMediaType").invoke("body", body);
  }

  /**
   * Returns a human-readable label for a binding source.
   *
   * @param source the binding source
   * @return the label used in error messages
   */
  public static String label(final BindingSource source) {
    return switch (source) {
      case PATH -> "path variable";
      case HEADER -> "header";
      case COOKIE -> "cookie";
      case BODY -> "request body";
      default -> "query parameter";
    };
  }
}
