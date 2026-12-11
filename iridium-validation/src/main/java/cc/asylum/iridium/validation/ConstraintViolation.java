package cc.asylum.iridium.validation;

import cc.asylum.iridium.serialization.Serializable;

@Serializable({
  Serializable.Format.JSON,
  Serializable.Format.XML
})
/**
 * A single validation failure for a field.
 *
 * @param field the failing field name
 * @param message the human-readable message
 * @param invalidValue the rejected value, or {@code null}
 */
public record ConstraintViolation(
    String field,
    String message,
    Object invalidValue) {
}
