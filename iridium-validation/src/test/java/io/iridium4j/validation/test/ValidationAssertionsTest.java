package io.iridium4j.validation.test;

import io.iridium4j.validation.Marked;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

final class ValidationAssertionsTest {

  @Test
  void assertsValidAndInvalidModels() {
    final Marked valid = new Marked("ok");
    assertEquals(valid, ValidationAssertions.assertValid(valid));
    assertThrows(AssertionError.class, () -> ValidationAssertions.assertInvalid(valid));

    final Marked invalid = new Marked("bad");
    ValidationAssertions.assertInvalid(invalid)
        .hasViolationCount(1)
        .hasViolationOn("name");

    ValidationAssertions.assertInvalid(null)
        .hasViolationCount(1)
        .hasMessageContaining("must not be null");

    assertThrows(AssertionError.class, () -> ValidationAssertions.assertValid(invalid));
    assertThrows(
        AssertionError.class,
        () -> ValidationAssertions.assertInvalid(invalid).hasViolationCount(2)
    );
    assertThrows(
        AssertionError.class,
        () -> ValidationAssertions.assertInvalid(invalid).hasViolationOn("missing")
    );
  }
}
