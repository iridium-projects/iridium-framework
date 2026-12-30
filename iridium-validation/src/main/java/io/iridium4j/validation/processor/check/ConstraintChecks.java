package io.iridium4j.validation.processor.check;

import io.iridium4j.core.annotation.Internal;

import javax.annotation.processing.Messager;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import java.util.List;

/**
 * Factory assembling the standard set of {@link ConstraintCheck} strategies.
 */
@Internal
public final class ConstraintChecks {

  private ConstraintChecks() {
  }

  /**
   * Returns all standard checks, including custom {@code @Constraint(validatedBy = ...)} checks.
   *
   * @param types    the type utilities
   * @param elements the element utilities
   * @param messager the diagnostics sink
   * @return the ordered list of checks
   */
  public static List<ConstraintCheck> all(final Types types, final Elements elements, final Messager messager) {
    return List.of(
      new PresenceChecks(types, elements),
      new NumericChecks(types, elements),
      new TextChecks(elements),
      new TemporalChecks(types, elements, messager),
      new FlagChecks(elements),
      new CustomConstraintCheck(elements)
    );
  }
}
