package cc.asylum.iridium.codegen.bean;

import cc.asylum.iridium.codegen.Processing;

import cc.asylum.forgery.expr.Expr;

import javax.lang.model.element.VariableElement;
import java.util.Optional;

/**
 * Binds a single constructor or method parameter to a generated expression.
 *
 * <p>Binders are discovered through {@link java.util.ServiceLoader}; the first
 * binder that returns a value wins.
 */
public interface ArgumentBinder {

  /**
   * Attempts to produce an expression that supplies the given parameter.
   *
   * @param parameter the parameter to bind
   * @param processing the current annotation-processing context
   * @return an expression for the argument, or empty if this binder does not
   *     handle the parameter
   */
  Optional<Expr> bind(final VariableElement parameter, final Processing processing);
}
