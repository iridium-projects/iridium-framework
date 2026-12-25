package io.iridium4j.ws;

import io.iridium4j.core.result.Result;
import io.iridium4j.validation.ConstraintViolation;
import io.iridium4j.validation.ValidationRegistrar;
import io.iridium4j.validation.ValidatorRegistry;

import java.util.List;

public final class TestValidationRegistrar implements ValidationRegistrar {

  @Override
  public void register(final ValidatorRegistry registry) {
    registry.register(Hello.class, value -> value.text() == null || value.text().isBlank()
        ? Result.err(List.of(new ConstraintViolation("text", "must not be blank", value.text())))
        : Result.ok(value));
  }
}
