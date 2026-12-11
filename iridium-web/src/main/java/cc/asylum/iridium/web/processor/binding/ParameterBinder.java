package cc.asylum.iridium.web.processor.binding;

import cc.asylum.forgery.expr.Expr;
import cc.asylum.iridium.codegen.write.Body;
import cc.asylum.iridium.core.annotation.Internal;

import javax.lang.model.element.VariableElement;
import java.util.Optional;

/**
 * Recognizes a category of controller parameters and emits the code that binds
 * them.
 */
@Internal
public interface ParameterBinder {

  /**
   * Tests whether this binder handles the given parameter.
   *
   * @param parameter the controller parameter
   * @return {@code true} if this binder applies
   */
  boolean matches(final VariableElement parameter);

  /**
   * Emits binding code for the parameter.
   *
   * @param body the method body being generated
   * @param parameter the controller parameter
   * @return an expression referring to the bound value, or empty when the
   *     parameter cannot be bound
   */
  Optional<Expr> emit(final Body body, final VariableElement parameter);
}
