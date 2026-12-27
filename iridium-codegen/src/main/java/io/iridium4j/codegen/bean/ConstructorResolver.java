package io.iridium4j.codegen.bean;

import javax.lang.model.element.Element;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import java.util.Optional;

/**
 * Selects the target constructor used to instantiate a managed bean type.
 *
 * <p>Resolvers are discovered through {@link java.util.ServiceLoader}; the
 * first resolver returning a non-empty result wins.
 */
public interface ConstructorResolver {

  /**
   * Attempts to select the target constructor for a bean type.
   *
   * @param type the bean type to inspect
   * @return the resolution outcome, or empty if this resolver does not handle
   *     the type
   */
  Optional<Resolution> resolve(final TypeElement type);

  /**
   * Outcome of constructor resolution for a bean type.
   */
  sealed interface Resolution {

    /**
     * Successful selection of a target constructor.
     *
     * @param constructor the selected constructor
     */
    record Resolved(ExecutableElement constructor) implements Resolution {
    }

    /**
     * Diagnostic rejection when no valid constructor can be selected.
     *
     * @param target  the element to attach the diagnostic to
     * @param message the compiler error message
     */
    record Rejected(Element target, String message) implements Resolution {
    }
  }
}
