package io.iridium4j.codegen.bean;

import io.iridium4j.codegen.Processing;

import io.iridium4j.forgery.expr.Expr;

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
   * @param parameter  the parameter to bind
   * @param processing the current annotation-processing context
   * @return an expression for the argument, or empty if this binder does not
   *     handle the parameter
   */
  Optional<Expr> bind(final VariableElement parameter, final Processing processing);

  /**
   * Attempts to produce an expression that supplies the given parameter using
   * the enclosing {@code BeanPool} expression when runtime lookups are needed.
   *
   * @param parameter  the parameter to bind
   * @param processing the current annotation-processing context
   * @param pool       expression referring to the active {@code BeanPool}, or
   *                   {@code null} when none is in scope
   * @return an expression for the argument, or empty if this binder does not
   *     handle the parameter
   */
  default Optional<Expr> bind(
      final VariableElement parameter,
      final Processing processing,
      final Expr pool
  ) {
    return this.bind(parameter, processing);
  }
}
