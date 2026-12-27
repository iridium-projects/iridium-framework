package io.iridium4j.ws;

import io.iridium4j.validation.ConstraintViolation;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Error frame sent to a client when a request cannot be handled.
 *
 * @param code       the machine-readable error code
 * @param message    the human-readable error message
 * @param violations the constraint violations, empty if none
 */
public record WebSocketError(
  String code,
  String message,
  List<ConstraintViolation> violations
) {

  /** The wire message type used for error frames. */
  public static final String TYPE = "iridium.error";

  /**
   * Defensively copies {@code violations} into an immutable list.
   */
  public WebSocketError {
    violations = violations == null ? List.of() : List.copyOf(violations);
  }

  /**
   * Builds the JSON-ready payload for this error, omitting raw invalid field
   * values to prevent secret reflection.
   *
   * @return a map containing the code, message and violations
   */
  public Map<String, Object> payload() {
    final Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("code", this.code);
    payload.put("message", this.message);

    final List<Map<String, Object>> rejected = this.violations.stream().map(violation -> {
      final Map<String, Object> item = new LinkedHashMap<>();
      item.put("field", violation.field());
      item.put("message", violation.message());
      return item;
    }).toList();

    payload.put("violations", rejected);
    return payload;
  }
}
