package cc.asylum.iridium.validation;

import io.avaje.jsonb.Json;

@Json
public record ConstraintViolation(
    String field,
    String message,
    Object invalidValue) {
}
