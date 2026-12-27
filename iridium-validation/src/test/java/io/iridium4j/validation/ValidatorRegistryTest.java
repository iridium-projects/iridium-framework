package io.iridium4j.validation;

import io.iridium4j.core.result.Result;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
final class ValidatorRegistryTest {

  @Mock
  private Validator<String> validator;

  @Test
  void registerGetAndClear() {
    final ValidatorRegistry registry = new ValidatorRegistry();
    when(validator.validate("ok")).thenReturn(Result.ok("ok"));
    registry.register(String.class, validator);
    assertSame(validator, registry.get(String.class));
    assertNull(registry.get(Integer.class));
    assertTrue(registry.get(String.class).validate("ok").isOk());
    verify(validator).validate("ok");
    registry.clear();
    assertNull(registry.get(String.class));
  }

  @Test
  void getFallsBackToRegisteredSuperclassAndPrefersExactMatch() {
    final ValidatorRegistry registry = new ValidatorRegistry();
    final Validator<BaseModel> baseValidator = value -> Result.ok(value);
    final Validator<ChildModel> childValidator = value -> Result.ok(value);

    registry.register(BaseModel.class, baseValidator);
    assertSame(baseValidator, registry.get(BaseModel.class));
    assertSame(baseValidator, registry.get(ChildModel.class));
    assertSame(baseValidator, registry.get(GrandChildModel.class));
    assertNull(registry.get(null));

    registry.register(ChildModel.class, childValidator);
    assertSame(childValidator, registry.get(ChildModel.class));
    assertSame(childValidator, registry.get(GrandChildModel.class));
    assertSame(baseValidator, registry.get(BaseModel.class));
  }

  private static class BaseModel {
  }

  private static class ChildModel extends BaseModel {
  }

  private static final class GrandChildModel extends ChildModel {
  }
}
