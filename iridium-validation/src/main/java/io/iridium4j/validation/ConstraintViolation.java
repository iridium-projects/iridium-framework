package io.iridium4j.validation;

import io.iridium4j.serialization.Serializable;

/**
 * A single validation failure for a field.
 *
 * @param field        the failing field name
 * @param message      the human-readable message
 * @param invalidValue the rejected value, or {@code null}
 */
@Serializable({
  Serializable.Format.JSON,
  Serializable.Format.XML
})
public record ConstraintViolation(
    String field,
    String message,
    Object invalidValue) {
}
