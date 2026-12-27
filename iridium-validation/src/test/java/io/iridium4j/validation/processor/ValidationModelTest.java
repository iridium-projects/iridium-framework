package io.iridium4j.validation.processor;

import io.iridium4j.codegen.Processing;
import io.iridium4j.validation.Valid;
import io.iridium4j.validation.annotation.AssertFalse;
import io.iridium4j.validation.annotation.Size;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ValidationModelTest {

  @Test
  void annotationsListsConstraintTypes() {
    final var names = ValidationModel.annotations();
    assertTrue(names.contains(AssertFalse.class.getCanonicalName()));
    assertTrue(names.contains(Size.class.getCanonicalName()));
    assertTrue(names.contains(Valid.class.getCanonicalName()));
    assertEquals(19, names.size());
  }

  @Test
  void finishIsANoopWhenNothingWasValidated() {
    final ValidationModel model = new ValidationModel();
    model.finish(Mockito.mock(Processing.class));
    model.finish(Mockito.mock(Processing.class));
  }
}
