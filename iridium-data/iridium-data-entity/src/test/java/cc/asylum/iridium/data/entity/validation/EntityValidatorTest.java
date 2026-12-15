package cc.asylum.iridium.data.entity.validation;

import cc.asylum.iridium.core.result.Result;
import cc.asylum.iridium.validation.ConstraintViolation;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class EntityValidatorTest {

  @Test
  void validatesValidEntity() {
    final Account account = new Account(1L, "alice", "alice@example.com", 28);

    final Result<Account, List<ConstraintViolation>> result = EntityValidator.validate(account);

    assertTrue(result.isOk());
    assertEquals(account, result.unwrap());
    assertTrue(EntityValidator.validateOrFail(account).isOk());
  }

  @Test
  void collectsConstraintViolationsForInvalidEntity() {
    final Account invalid = new Account(1L, "   ", "not-an-email", 0);

    final Result<Account, List<ConstraintViolation>> result = EntityValidator.validate(invalid);

    assertTrue(result.isErr());
    assertEquals(3, result.unwrapErr().size());

    final Result<Account, Exception> failed = EntityValidator.validateOrFail(invalid);
    assertTrue(failed.isErr());
    final EntityValidationException exception =
        assertInstanceOf(EntityValidationException.class, failed.unwrapErr());
    assertEquals(3, exception.violations().size());
    assertTrue(exception.getMessage().contains("Entity validation failed"));
  }

  @Test
  void validatesCollectionOfEntities() {
    final Account valid = new Account(1L, "alice", "alice@example.com", 28);
    final Account invalid = new Account(2L, "", "bad", -1);

    assertTrue(EntityValidator.validateAll(List.of(valid)).isOk());

    final Result<List<Account>, Exception> failed =
        EntityValidator.validateAll(List.of(valid, invalid));
    assertTrue(failed.isErr());
    final EntityValidationException exception =
        assertInstanceOf(EntityValidationException.class, failed.unwrapErr());
    assertEquals(3, exception.violations().size());
  }
}
