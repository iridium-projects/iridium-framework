package cc.asylum.iridium.validation;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mockStatic;

final class ValidationLifecycleTest {

  @Test
  void reloadResetsAndReinitializesValidation() {
    final ValidationLifecycle lifecycle = new ValidationLifecycle();
    assertEquals(ValidationLifecycle.PRIORITY, lifecycle.priority());

    try (MockedStatic<Validation> validation = mockStatic(Validation.class)) {
      lifecycle.reload();

      final InOrder order = inOrder(Validation.class);
      order.verify(validation, Validation::reset);
      order.verify(validation, Validation::initialize);
    }
  }
}
