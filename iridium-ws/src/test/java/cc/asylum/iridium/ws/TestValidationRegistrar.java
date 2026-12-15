package cc.asylum.iridium.ws;

import cc.asylum.iridium.core.result.Result;
import cc.asylum.iridium.validation.ConstraintViolation;
import cc.asylum.iridium.validation.ValidationRegistrar;
import cc.asylum.iridium.validation.ValidatorRegistry;

import java.util.List;

public final class TestValidationRegistrar implements ValidationRegistrar {

  @Override
  public void register(final ValidatorRegistry registry) {
    registry.register(Hello.class, value -> value.text() == null || value.text().isBlank()
        ? Result.err(List.of(new ConstraintViolation("text", "must not be blank", value.text())))
        : Result.ok(value));
  }
}
