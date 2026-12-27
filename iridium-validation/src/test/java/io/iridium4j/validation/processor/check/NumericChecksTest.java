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
import io.iridium4j.validation.annotation.Digits;
import io.iridium4j.validation.annotation.Max;
import io.iridium4j.validation.annotation.Min;
import io.iridium4j.validation.annotation.Negative;
import io.iridium4j.validation.annotation.NegativeOrZero;
import io.iridium4j.validation.annotation.Positive;
import io.iridium4j.validation.annotation.PositiveOrZero;
import io.iridium4j.validation.processor.Mirrors;
import io.iridium4j.validation.processor.ValidationProcessor;
import org.junit.jupiter.api.Test;

import javax.lang.model.element.Element;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

final class NumericChecksTest {

  @Test
  void primitiveBoundsSignsAndDigits() {
    final NumericChecks checks = new NumericChecks(mock(Types.class), mock(Elements.class));
    final Element bare = mock(Element.class);
    assertTrue(checks.emit(this.field("n", Mirrors.primitive(TypeKind.INT), bare), Map.of()).isEmpty());

    final Element marked = mock(Element.class);
    when(marked.getAnnotation(Min.class)).thenAnswer(invocation -> this.min(1));
    when(marked.getAnnotation(Max.class)).thenAnswer(invocation -> this.max(9));
    when(marked.getAnnotation(Positive.class)).thenAnswer(invocation -> this.positive());
    when(marked.getAnnotation(Negative.class)).thenAnswer(invocation -> this.negative());
    when(marked.getAnnotation(PositiveOrZero.class)).thenAnswer(invocation -> this.positiveOrZero());
    when(marked.getAnnotation(NegativeOrZero.class)).thenAnswer(invocation -> this.negativeOrZero());
    when(marked.getAnnotation(Digits.class)).thenAnswer(invocation -> this.digits(3, 2));
    assertEquals(7, checks.emit(this.field("n", Mirrors.primitive(TypeKind.LONG), marked), Map.of()).size());
    assertEquals(7, checks.emit(this.field("boxed", Mirrors.declared("java.lang.Integer"), marked), Map.of()).size());
    assertEquals(7, checks.emit(this.field("d", Mirrors.primitive(TypeKind.DOUBLE), marked), Map.of()).size());
    assertEquals(7, checks.emit(this.field("f", Mirrors.primitive(TypeKind.FLOAT), marked), Map.of()).size());
    assertEquals(7, checks.emit(this.field("bd", Mirrors.declared("java.lang.Double"), marked), Map.of()).size());
    assertEquals(7, checks.emit(this.field("bf", Mirrors.declared("java.lang.Float"), marked), Map.of()).size());
  }

  @Test
  void bigDecimalAndBigIntegerCompare() {
    final Types types = mock(Types.class);
    final Elements elements = mock(Elements.class);
    final TypeMirror decimal = Mirrors.declared(BigDecimal.class.getCanonicalName());
    final TypeMirror integer = Mirrors.declared(BigInteger.class.getCanonicalName());
    this.same(types, elements, decimal, BigDecimal.class);
    this.same(types, elements, integer, BigInteger.class);
    final NumericChecks checks = new NumericChecks(types, elements);
    final Element marked = mock(Element.class);
    when(marked.getAnnotation(Min.class)).thenAnswer(invocation -> this.min(0));
    when(marked.getAnnotation(Max.class)).thenAnswer(invocation -> this.max(10));
    when(marked.getAnnotation(Positive.class)).thenAnswer(invocation -> this.positive());
    when(marked.getAnnotation(Digits.class)).thenAnswer(invocation -> this.digits(4, 0));
    assertEquals(4, checks.emit(this.field("money", decimal, marked), Map.of()).size());
    assertEquals(4, checks.emit(this.field("count", integer, marked), Map.of()).size());
  }

  @Test
  void nanAndInfinityAreRejectedByAllFloatingConstraints() throws Exception {
    final SourceFile dto = SourceFile.of("app.FloatingDto", """
      package app;

      import io.iridium4j.validation.annotation.Digits;
      import io.iridium4j.validation.annotation.Max;
      import io.iridium4j.validation.annotation.Min;
      import io.iridium4j.validation.annotation.Negative;
      import io.iridium4j.validation.annotation.NegativeOrZero;
      import io.iridium4j.validation.annotation.Positive;
      import io.iridium4j.validation.annotation.PositiveOrZero;

      public record FloatingDto(
        @Min(0) @Max(100) @Positive @PositiveOrZero @Digits(integer = 4, fraction = 2) double posDouble,
        @Negative @NegativeOrZero @Digits(integer = 4, fraction = 2) float negFloat,
        @Min(0) @Max(100) @Positive @Digits(integer = 4, fraction = 2) Double boxedDouble,
        @Negative @Digits(integer = 4, fraction = 2) Float boxedFloat
      ) {
      }
      """);

    try (final CompilationResult result = CompilationTester.compile(new ValidationProcessor(), dto)) {
      result.assertSucceeded();
      final Validator<Object> validator = this.loadValidator(result, "app.FloatingDto");
      final Class<?> dtoClass = result.loadClass("app.FloatingDto");
      final var ctor = dtoClass.getDeclaredConstructor(double.class, float.class, Double.class, Float.class);

      final Object valid = ctor.newInstance(12.5, -3.25f, 42.0, -1.5f);
      assertTrue(validator.validate(valid).isOk());

      final Object nullsOk = ctor.newInstance(1.0, -1.0f, null, null);
      assertTrue(validator.validate(nullsOk).isOk());

      final Object allNan = ctor.newInstance(Double.NaN, Float.NaN, Double.NaN, Float.NaN);
      final Result<Object, List<ConstraintViolation>> nanResult = validator.validate(allNan);
      assertTrue(nanResult.isErr());
      final List<ConstraintViolation> nanViolations = nanResult.unwrapErr();
      assertEquals(5, nanViolations.stream().filter(v -> "posDouble".equals(v.field())).count());
      assertEquals(3, nanViolations.stream().filter(v -> "negFloat".equals(v.field())).count());
      assertEquals(4, nanViolations.stream().filter(v -> "boxedDouble".equals(v.field())).count());
      assertEquals(2, nanViolations.stream().filter(v -> "boxedFloat".equals(v.field())).count());

      final Object infinities = ctor.newInstance(
        Double.POSITIVE_INFINITY,
        Float.NEGATIVE_INFINITY,
        Double.NEGATIVE_INFINITY,
        Float.POSITIVE_INFINITY
      );
      final Result<Object, List<ConstraintViolation>> infResult = validator.validate(infinities);
      assertTrue(infResult.isErr());
      final List<ConstraintViolation> infViolations = infResult.unwrapErr();
      assertTrue(infViolations.stream().anyMatch(v -> "posDouble".equals(v.field()) && v.message().contains("out of bounds")));
      assertTrue(infViolations.stream().anyMatch(v -> "negFloat".equals(v.field()) && v.message().contains("out of bounds")));
      assertTrue(infViolations.stream().anyMatch(v -> "boxedDouble".equals(v.field()) && v.message().contains("out of bounds")));
      assertTrue(infViolations.stream().anyMatch(v -> "boxedFloat".equals(v.field()) && v.message().contains("out of bounds")));
    }
  }

  @Test
  void digitsRejectsExtremeBigDecimalExponentWithoutOverflow() throws Exception {
    final SourceFile dto = SourceFile.of("app.DigitsDto", """
      package app;

      import io.iridium4j.validation.annotation.Digits;
      import java.math.BigDecimal;
      import java.math.BigInteger;

      public record DigitsDto(
        @Digits(integer = 6, fraction = 2) BigDecimal amount,
        @Digits(integer = 6, fraction = 0) BigInteger count
      ) {
      }
      """);

    try (final CompilationResult result = CompilationTester.compile(new ValidationProcessor(), dto)) {
      result.assertSucceeded();
      final Validator<Object> validator = this.loadValidator(result, "app.DigitsDto");
      final Class<?> dtoClass = result.loadClass("app.DigitsDto");
      final var ctor = dtoClass.getDeclaredConstructor(BigDecimal.class, BigInteger.class);

      assertTrue(validator.validate(ctor.newInstance(new BigDecimal("123456.78"), BigInteger.valueOf(123456))).isOk());

      final Object extreme = ctor.newInstance(new BigDecimal("1e2147483647"), BigInteger.valueOf(1));
      final Result<Object, List<ConstraintViolation>> extremeResult = validator.validate(extreme);
      assertTrue(extremeResult.isErr());
      assertEquals(1, extremeResult.unwrapErr().size());
      assertEquals("amount", extremeResult.unwrapErr().getFirst().field());

      final Object bigIntTooLarge = ctor.newInstance(new BigDecimal("1.23"), BigInteger.valueOf(1234567));
      final Result<Object, List<ConstraintViolation>> bigIntResult = validator.validate(bigIntTooLarge);
      assertTrue(bigIntResult.isErr());
      assertEquals("count", bigIntResult.unwrapErr().getFirst().field());

      final Object fractionTooLong = ctor.newInstance(new BigDecimal("1.234"), BigInteger.ONE);
      assertTrue(validator.validate(fractionTooLong).isErr());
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

  private void same(final Types types, final Elements elements, final TypeMirror type, final Class<?> target) {
    final TypeElement element = mock(TypeElement.class);
    final TypeMirror mirror = mock(TypeMirror.class);
    when(element.asType()).thenAnswer(invocation -> mirror);
    when(elements.getTypeElement(target.getCanonicalName())).thenAnswer(invocation -> element);
    when(types.isSameType(type, mirror)).thenAnswer(invocation -> true);
  }

  private ValidatedField field(final String name, final TypeMirror type, final Element element) {
    return new ValidatedField(name, type, element, Exprs.name(name));
  }

  private Min min(final long value) {
    return new Min() {
      @Override
      public long value() {
        return value;
      }

      @Override
      public Class<? extends java.lang.annotation.Annotation> annotationType() {
        return Min.class;
      }
    };
  }

  private Max max(final long value) {
    return new Max() {
      @Override
      public long value() {
        return value;
      }

      @Override
      public Class<? extends java.lang.annotation.Annotation> annotationType() {
        return Max.class;
      }
    };
  }

  private Digits digits(final int integer, final int fraction) {
    return new Digits() {
      @Override
      public int integer() {
        return integer;
      }

      @Override
      public int fraction() {
        return fraction;
      }

      @Override
      public Class<? extends java.lang.annotation.Annotation> annotationType() {
        return Digits.class;
      }
    };
  }

  private Positive positive() {
    return new Positive() {
      @Override
      public Class<? extends java.lang.annotation.Annotation> annotationType() {
        return Positive.class;
      }
    };
  }

  private Negative negative() {
    return new Negative() {
      @Override
      public Class<? extends java.lang.annotation.Annotation> annotationType() {
        return Negative.class;
      }
    };
  }

  private PositiveOrZero positiveOrZero() {
    return new PositiveOrZero() {
      @Override
      public Class<? extends java.lang.annotation.Annotation> annotationType() {
        return PositiveOrZero.class;
      }
    };
  }

  private NegativeOrZero negativeOrZero() {
    return new NegativeOrZero() {
      @Override
      public Class<? extends java.lang.annotation.Annotation> annotationType() {
        return NegativeOrZero.class;
      }
    };
  }
}
