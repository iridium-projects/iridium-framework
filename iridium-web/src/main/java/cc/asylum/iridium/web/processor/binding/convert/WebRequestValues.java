package cc.asylum.iridium.web.processor.binding.convert;

import cc.asylum.forgery.expr.Expr;
import cc.asylum.iridium.codegen.code.Exprs;
import cc.asylum.iridium.core.annotation.Internal;
import cc.asylum.iridium.web.controller.Parameters;
import cc.asylum.iridium.web.response.Response;

/**
 * {@link RequestValues} implementation for generated web handlers.
 */
@Internal
public final class WebRequestValues implements RequestValues {

  private static final Expr REQUEST = Exprs.name("_request");

  /**
   * Emits an expression reading a single query parameter or header.
   *
   * @param header whether to read a header
   * @param name the value name
   * @param fallback expression used when the value is absent
   * @return the read expression
   */
  @Override
  public Expr one(final boolean header, final String name, final Expr fallback) {
    return Exprs.invokeStatic(Parameters.class, header ? "header" : "query", REQUEST, Expr.lit(name), fallback);
  }

  /**
   * Emits an expression reading all query parameter or header values.
   *
   * @param header whether to read headers
   * @param name the value name
   * @return the read expression
   */
  @Override
  public Expr many(final boolean header, final String name) {
    return Exprs.invokeStatic(Parameters.class, header ? "headers" : "queries", REQUEST, Expr.lit(name));
  }

  /**
   * Emits an expression returning a {@code 400 Bad Request} for an invalid
   * value.
   *
   * @param raw the offending raw value, possibly {@code null}
   * @param param the parameter name used in the message
   * @return the response expression
   */
  @Override
  public Expr invalid(final Expr raw, final String param) {
    final Expr message = raw == null
        ? Expr.lit("Invalid value for '" + param + "'")
        : Expr.lit("Invalid value '").concat(raw).concat(Expr.lit("' for '" + param + "'"));
    return Exprs.invokeStatic(Response.class, "badRequest").invoke("body", message);
  }
}
