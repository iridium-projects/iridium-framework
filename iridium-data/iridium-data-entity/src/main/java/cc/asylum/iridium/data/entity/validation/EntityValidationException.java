package cc.asylum.iridium.data.entity.validation;

import cc.asylum.iridium.validation.ConstraintViolation;
import lombok.NonNull;

import java.util.List;

/**
 * Exception thrown when an entity fails constraint validation through
 * {@link cc.asylum.iridium.validation.Validation}.
 */
public class EntityValidationException extends RuntimeException {

  /** The constraint violations that caused this failure. */
  private final transient List<ConstraintViolation> violations;

  /**
   * Creates a validation exception for the given constraint violations.
   *
   * @param violations the collected constraint violations (must not be empty)
   */
  public EntityValidationException(final @NonNull List<ConstraintViolation> violations) {
    super(buildMessage(violations));
    this.violations = List.copyOf(violations);
  }

  /**
   * Returns an immutable list of all constraint violations that caused this failure.
   *
   * @return the constraint violations
   */
  public List<ConstraintViolation> violations() {
    return violations;
  }

  private static String buildMessage(final List<ConstraintViolation> violations) {
    final StringBuilder message = new StringBuilder("Entity validation failed");
    if (violations.isEmpty()) {
      return message.toString();
    }
    message.append(": ");
    for (int i = 0; i < violations.size(); i++) {
      if (i > 0) {
        message.append("; ");
      }
      final ConstraintViolation violation = violations.get(i);
      if (violation.field() != null && !violation.field().isBlank()) {
        message.append(violation.field()).append(' ');
      }
      message.append(violation.message());
    }
    return message.toString();
  }
}
