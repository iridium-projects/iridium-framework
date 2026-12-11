package cc.asylum.iridium.web.processor.binding.convert;

import cc.asylum.forgery.expr.Expr;
import cc.asylum.iridium.core.annotation.Internal;

/**
 * Emits expressions that read one or many request values and build error
 * responses.
 */
@Internal
public interface RequestValues {

  /**
   * Emits an expression reading a single value.
   *
   * @param header whether to read a header rather than a query parameter
   * @param name the value name
   * @param fallback expression used when the value is absent
   * @return the read expression
   */
  Expr one(
    final boolean header,
    final String name,
    final Expr fallback);

  /**
   * Emits an expression reading all values.
   *
   * @param header whether to read headers rather than query parameters
   * @param name the value name
   * @return the read expression
   */
  Expr many(final boolean header, final String name);

  /**
   * Emits an expression returning an invalid-value response.
   *
   * @param raw the offending raw value, possibly {@code null}
   * @param param the parameter name used in the message
   * @return the response expression
   */
  Expr invalid(final Expr raw, final String param);
}
