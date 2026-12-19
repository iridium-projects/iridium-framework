package cc.asylum.iridium.config.processor;

import cc.asylum.forgery.expr.Expr;
import cc.asylum.iridium.codegen.ServiceProvider;
import cc.asylum.iridium.codegen.bean.ArgumentBinder;
import cc.asylum.iridium.codegen.Processing;
import cc.asylum.iridium.config.Value;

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
    if (parameter.getAnnotation(Value.class) == null) {
      return Optional.empty();
    }
    return Optional.ofNullable(ConfigBinding.bindValue(processing, parameter));
  }
}
