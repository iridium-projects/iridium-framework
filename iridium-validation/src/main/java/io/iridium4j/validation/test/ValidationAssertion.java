package io.iridium4j.validation.test;

import io.iridium4j.validation.ConstraintViolation;

import java.util.List;
import java.util.Objects;

/**
 * Fluent assertions over validation {@link ConstraintViolation} failures.
 */
public final class ValidationAssertion {

  private final List<ConstraintViolation> violations;

  /**
   * Creates an assertion wrapper around the given constraint violations.
   *
   * @param violations the reported constraint violations
   */
  ValidationAssertion(final List<ConstraintViolation> violations) {
    this.violations = List.copyOf(Objects.requireNonNull(violations, "violations must not be null"));
  }

  /**
   * Returns the collected constraint violations.
   *
   * @return immutable list of violations
   */
  public List<ConstraintViolation> violations() {
    return this.violations;
  }

  /**
   * Asserts that exactly {@code expected} violations were reported.
   *
   * @param expected expected violation count
   * @return this assertion
   */
  public ValidationAssertion hasViolationCount(final int expected) {
    if (this.violations.size() != expected) {
      throw new AssertionError(
          String.format("Expected %d validation violation(s) but got %d: %s",
              expected, this.violations.size(), this.violations)
      );
    }
    return this;
  }

  /**
   * Asserts that at least one violation targets {@code field}.
   *
   * @param field expected field name
   * @return this assertion
   */
  public ValidationAssertion hasViolationOn(final String field) {
    Objects.requireNonNull(field, "field must not be null");
    final boolean matched = this.violations.stream()
        .anyMatch(v -> field.equals(v.field()));
    if (!matched) {
      throw new AssertionError(
          String.format("Expected a validation violation on field '%s' but got: %s", field, this.violations)
      );
    }
    return this;
  }

  /**
   * Asserts that at least one violation message contains {@code substring}.
   *
   * @param substring expected message fragment
   * @return this assertion
   */
  public ValidationAssertion hasMessageContaining(final String substring) {
    Objects.requireNonNull(substring, "substring must not be null");
    final boolean matched = this.violations.stream()
        .anyMatch(v -> v.message() != null && v.message().contains(substring));
    if (!matched) {
      throw new AssertionError(
          String.format("Expected a validation violation message containing '%s' but got: %s",
              substring, this.violations)
      );
    }
    return this;
  }
}
