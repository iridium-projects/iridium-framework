package cc.asylum.iridium.validation;

import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mockStatic;

final class ValidationLifecycleTest {

  @Test
  void startInitializesValidation() {
    final ValidationLifecycle lifecycle = new ValidationLifecycle();
    assertEquals(ValidationLifecycle.PRIORITY, lifecycle.priority());

    try (MockedStatic<Validation> validation = mockStatic(Validation.class)) {
      lifecycle.start();
      validation.verify(Validation::initialize);
    }
  }

  @Test
  void reloadCallsValidationReload() {
    final ValidationLifecycle lifecycle = new ValidationLifecycle();

    try (MockedStatic<Validation> validation = mockStatic(Validation.class)) {
      lifecycle.reload();
      validation.verify(Validation::reload);
    }
  }
}
