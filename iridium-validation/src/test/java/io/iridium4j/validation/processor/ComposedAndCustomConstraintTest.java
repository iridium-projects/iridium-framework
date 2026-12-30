package io.iridium4j.validation.processor;

import io.iridium4j.codegen.test.CompilationResult;
import io.iridium4j.codegen.test.CompilationTester;
import io.iridium4j.codegen.test.SourceFile;
import io.iridium4j.core.result.Result;
import io.iridium4j.validation.ConstraintViolation;
import io.iridium4j.validation.ValidationRegistrar;
import io.iridium4j.validation.Validator;
import io.iridium4j.validation.ValidatorRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ComposedAndCustomConstraintTest {

  @Test
  @SuppressWarnings({ "rawtypes", "unchecked" })
  void generatesValidatorsForComposedAndCustomConstraints() throws Exception {
    try (final CompilationResult result = CompilationTester.compile(
      new ValidationProcessor(),
      SourceFile.of("app.ValidSlug", """
        package app;
        import io.iridium4j.validation.annotation.NotBlank;
        import io.iridium4j.validation.annotation.Pattern;
        import io.iridium4j.validation.annotation.Size;
        import java.lang.annotation.*;
        @Target({ElementType.FIELD, ElementType.ANNOTATION_TYPE})
        @Retention(RetentionPolicy.RUNTIME)
        @NotBlank
        @Size(min = 3, max = 16)
        @Pattern(regexp = "^[a-z0-9-]+$")
        public @interface ValidSlug {}
        """),
      SourceFile.of("app.StartsWithValidator", """
        package app;
        import io.iridium4j.validation.ConstraintValidator;
        public final class StartsWithValidator implements ConstraintValidator<StartsWith, String> {
          private String prefix = "";
          @Override
          public void initialize(final StartsWith constraint) {
            this.prefix = constraint.value();
          }
          @Override
          public boolean isValid(final String value) {
            return value == null || value.startsWith(this.prefix);
          }
        }
        """),
      SourceFile.of("app.StartsWith", """
        package app;
        import io.iridium4j.validation.annotation.Constraint;
        import java.lang.annotation.*;
        @Target({ElementType.FIELD, ElementType.ANNOTATION_TYPE})
        @Retention(RetentionPolicy.RUNTIME)
        @Constraint(validatedBy = StartsWithValidator.class)
        public @interface StartsWith {
          String value();
          String message() default "must start with required prefix";
        }
        """),
      SourceFile.of("app.ArticleDto", """
        package app;
        public record ArticleDto(
          @ValidSlug String slug,
          @StartsWith(value = "ir-", message = "code must start with ir-") String code
        ) {}
        """)
    )) {
      result.assertSucceeded();
      final List<ValidationRegistrar> registrars = result.loadServices(ValidationRegistrar.class);
      assertEquals(1, registrars.size());

      final ValidatorRegistry registry = new ValidatorRegistry();
      registrars.getFirst().register(registry);

      final Class<?> dtoClass = result.loadClass("app.ArticleDto");
      final Validator validator = registry.get((Class) dtoClass);

      final Object valid = dtoClass.getConstructor(String.class, String.class).newInstance("my-slug", "ir-123");
      final Result<?, List<ConstraintViolation>> ok = validator.validate(valid);
      assertTrue(ok.isOk(), ok.toString());

      final Object invalid = dtoClass.getConstructor(String.class, String.class).newInstance("A!", "bad-123");
      final Result<?, List<ConstraintViolation>> err = validator.validate(invalid);
      assertTrue(err.isErr());
      final List<ConstraintViolation> violations = err.unwrapErr();
      assertTrue(violations.stream().anyMatch(v -> "slug".equals(v.field()) && v.message().contains("size")), violations.toString());
      assertTrue(violations.stream().anyMatch(v -> "slug".equals(v.field()) && v.message().contains("must match")), violations.toString());
      assertTrue(violations.stream().anyMatch(v -> "code".equals(v.field()) && v.message().equals("code must start with ir-")), violations.toString());
    }
  }
}
