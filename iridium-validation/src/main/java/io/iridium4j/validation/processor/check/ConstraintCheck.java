package io.iridium4j.validation.processor.check;

import io.iridium4j.forgery.stmt.Stmt;
import io.iridium4j.core.annotation.Internal;

import java.util.List;
import java.util.Map;

/**
 * Emits generated validation statements for a single field. This is an
 * internal code-generation SPI.
 */
@Internal
public interface ConstraintCheck {

  /**
   * Returns statements that report violations for the field.
   *
   * @param field the field being validated
   * @param patterns pattern constants available to the generated code
   * @return the emitted statements
   */
  List<Stmt> emit(final ValidatedField field, final Map<String, String> patterns);
}
