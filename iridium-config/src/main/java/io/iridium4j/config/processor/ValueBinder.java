package io.iridium4j.config.processor;

import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.codegen.ServiceProvider;
import io.iridium4j.codegen.bean.ArgumentBinder;
import io.iridium4j.codegen.Processing;
import io.iridium4j.config.Value;

import javax.lang.model.element.VariableElement;
import java.util.Optional;

/**
 * Binds {@code @Value} constructor parameters to configuration lookups during
 * annotation processing.
 */
@ServiceProvider
public final class ValueBinder implements ArgumentBinder {

  /**
   * Returns the configuration expression for a {@code @Value} parameter.
   *
   * @param parameter the constructor parameter
   * @param processing the processing context
   * @return the value expression, or empty when the parameter is not annotated
   */
  @Override
  public Optional<Expr> bind(final VariableElement parameter, final Processing processing) {
    return this.bind(parameter, processing, null);
  }

  @Override
  public Optional<Expr> bind(
      final VariableElement parameter,
      final Processing processing,
      final Expr pool
  ) {
    if (parameter.getAnnotation(Value.class) == null) {
      return Optional.empty();
    }
    return Optional.ofNullable(ConfigBinding.bindValue(processing, parameter, pool));
  }
}
