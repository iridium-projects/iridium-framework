package io.iridium4j.validation.processor.check;

import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.codegen.test.CompilationResult;
import io.iridium4j.codegen.test.CompilationTester;
import io.iridium4j.codegen.test.SourceFile;
import io.iridium4j.core.result.Result;
import io.iridium4j.validation.ConstraintViolation;
import io.iridium4j.validation.ValidationRegistrar;
import io.iridium4j.validation.Validator;
import io.iridium4j.validation.ValidatorRegistry;
import io.iridium4j.validation.annotation.Email;
import io.iridium4j.validation.annotation.Pattern;
import io.iridium4j.validation.processor.ValidationProcessor;
import org.junit.jupiter.api.Test;

import javax.lang.model.element.Element;
import javax.lang.model.type.TypeMirror;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

final class TextChecksTest {

  @Test
  void matchesNamedPatternsAndEmail() {
    final TextChecks checks = new TextChecks();
    final Element empty = mock(Element.class);
    assertTrue(checks.emit(this.field("plain", empty), Map.of()).isEmpty());

    final Element marked = mock(Element.class);
    when(marked.getAnnotation(Pattern.class)).thenAnswer(invocation -> this.pattern("a+"));
    when(marked.getAnnotation(Email.class)).thenAnswer(invocation -> this.email());
    assertEquals(2, checks.emit(this.field("mail", marked), Map.of("PATTERN_0", "a+", "EMAIL_0", TextChecks.EMAIL_REGEX)).size());
  }

  @Test
  void missingPatternNameFails() {
    final TextChecks checks = new TextChecks();
    final Element marked = mock(Element.class);
    when(marked.getAnnotation(Pattern.class)).thenAnswer(invocation -> this.pattern("z+"));
    assertThrows(IllegalStateException.class, () -> checks.emit(this.field("code", marked), Map.of("PATTERN_0", "a+")));
  }

  @Test
  void emailRegexIsStackSafeForFiveThousandDomainLabels() {
    final java.util.regex.Pattern compiled = java.util.regex.Pattern.compile(TextChecks.EMAIL_REGEX);
    assertTrue(compiled.matcher("user@example.com").matches());
    assertTrue(compiled.matcher("first.last+tag@sub.example.co.uk").matches());
    assertFalse(compiled.matcher("user@localhost").matches());
    assertFalse(compiled.matcher("user@.example.com").matches());
    assertFalse(compiled.matcher("user@example.com.").matches());
    assertFalse(compiled.matcher("user@example..com").matches());
    assertFalse(compiled.matcher("a b@example.com").matches());

    final String fiveThousandLabels = "a@b" + ".c".repeat(5_000);
    assertTrue(compiled.matcher(fiveThousandLabels).matches());
    assertFalse(compiled.matcher(fiveThousandLabels + ".").matches());
  }

  @Test
  void emailConstraintEnforcesMaxLengthAndStackSafety() throws Exception {
    assertEquals(254, TextChecks.MAX_EMAIL_LENGTH);
    final SourceFile dto = SourceFile.of("app.EmailDto", """
      package app;

      import io.iridium4j.validation.annotation.Email;

      public record EmailDto(@Email String email) {
      }
      """);

    try (final CompilationResult result = CompilationTester.compile(new ValidationProcessor(), dto)) {
      result.assertSucceeded();
      final Validator<Object> validator = this.loadValidator(result, "app.EmailDto");
      final Class<?> dtoClass = result.loadClass("app.EmailDto");
      final var ctor = dtoClass.getDeclaredConstructor(String.class);

      assertTrue(validator.validate(ctor.newInstance((Object) null)).isOk());
      assertTrue(validator.validate(ctor.newInstance("user@example.com")).isOk());

      final String exactMax = "a".repeat(244) + "@b.example";
      assertEquals(254, exactMax.length());
      assertTrue(validator.validate(ctor.newInstance(exactMax)).isOk());

      final String overMax = "a".repeat(245) + "@b.example";
      assertEquals(255, overMax.length());
      final Result<Object, List<ConstraintViolation>> overMaxResult = validator.validate(ctor.newInstance(overMax));
      assertTrue(overMaxResult.isErr());
      assertEquals("email", overMaxResult.unwrapErr().getFirst().field());

      final String fiveThousandLabels = "a@b" + ".c".repeat(5_000);
      final Result<Object, List<ConstraintViolation>> deepResult = validator.validate(ctor.newInstance(fiveThousandLabels));
      assertTrue(deepResult.isErr());
      assertEquals("email", deepResult.unwrapErr().getFirst().field());
    }
  }

  @SuppressWarnings("unchecked")
  private Validator<Object> loadValidator(final CompilationResult result, final String dtoFqcn) throws Exception {
    final var serviceFile = result.classesDir().resolve("META-INF/services/io.iridium4j.validation.ValidationRegistrar");
    final String registrarFqcn = Files.readString(serviceFile).trim();
    final ValidationRegistrar registrar = (ValidationRegistrar) result.loadClass(registrarFqcn).getDeclaredConstructor().newInstance();
    final ValidatorRegistry registry = new ValidatorRegistry();
    registrar.register(registry);
    final Class<Object> dtoClass = (Class<Object>) result.loadClass(dtoFqcn);
    final Validator<Object> validator = registry.get(dtoClass);
    assertNotNull(validator);
    return validator;
  }

  private ValidatedField field(final String name, final Element element) {
    return new ValidatedField(name, mock(TypeMirror.class), element, Exprs.name(name));
  }

  private Pattern pattern(final String regexp) {
    return new Pattern() {
      @Override
      public String regexp() {
        return regexp;
      }

      @Override
      public Class<? extends java.lang.annotation.Annotation> annotationType() {
        return Pattern.class;
      }
    };
  }

  private Email email() {
    return new Email() {
      @Override
      public Class<? extends java.lang.annotation.Annotation> annotationType() {
        return Email.class;
      }
    };
  }
}
