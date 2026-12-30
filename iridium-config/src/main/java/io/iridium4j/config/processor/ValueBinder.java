package io.iridium4j.config.processor;

import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.ServiceProvider;
import io.iridium4j.codegen.bean.ArgumentBinder;
import io.iridium4j.codegen.model.MergedAnnotations;
import io.iridium4j.config.Value;
import io.iridium4j.forgery.expr.Expr;

import javax.lang.model.element.VariableElement;
import java.util.Optional;

/**
 * Binds {@code @Value} constructor parameters (directly or via composed
 * meta-annotations) to configuration lookups during annotation processing.
 */
@ServiceProvider
public final class ValueBinder implements ArgumentBinder {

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
    final boolean hasValue = parameter.getAnnotation(Value.class) != null
      || MergedAnnotations.from(processing, parameter).isPresent(Value.class);
    if (!hasValue) {
      return Optional.empty();
    }
    return Optional.ofNullable(ConfigBinding.bindValue(processing, parameter, pool));
  }
}
