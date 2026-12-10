package cc.asylum.iridium.validation;

import cc.asylum.iridium.serialization.Serializable;

@Serializable({
  Serializable.Format.JSON,
  Serializable.Format.XML
})
public record ConstraintViolation(
    String field,
    String message,
    Object invalidValue) {
}
