package io.iridium4j.validation.processor;

import io.iridium4j.codegen.test.CompilationResult;
import io.iridium4j.codegen.test.CompilationTester;
import io.iridium4j.codegen.test.SourceFile;
import io.iridium4j.core.result.Result;
import io.iridium4j.validation.ConstraintViolation;
import io.iridium4j.validation.Validation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Array;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ValidationIntegrationTest {

  @AfterEach
  void reset() {
    Validation.reset();
  }

  @Test
  void enforcesInheritedSuperclassConstraints() throws Exception {
    final SourceFile account = SourceFile.of("app.Account", """
      package app;

      import io.iridium4j.validation.annotation.Max;
      import io.iridium4j.validation.annotation.NotBlank;

      public class Account {
        @NotBlank
        private String owner;
        @Max(100)
        public int limit;

        public Account(final String owner, final int limit) {
          this.owner = owner;
          this.limit = limit;
        }

        public String getOwner() {
          return this.owner;
        }
      }
      """);
    final SourceFile savings = SourceFile.of("app.Savings", """
      package app;

      import io.iridium4j.validation.annotation.Max;

      public class Savings extends Account {
        @Max(10)
        private int rate;

        public Savings(final String owner, final int limit, final int rate) {
          super(owner, limit);
          this.rate = rate;
        }

        public int getRate() {
          return this.rate;
        }
      }
      """);

    try (final CompilationResult result = CompilationTester.compile(new ValidationProcessor(), account, savings)) {
      result.assertSucceeded();
      this.withCompiledValidators(result, "app.Savings", () -> {
        final Class<?> savingsClass = result.loadClass("app.Savings");
        final var ctor = savingsClass.getDeclaredConstructor(String.class, int.class, int.class);

        final Object invalidInherited = ctor.newInstance("", 5000, 1);
        final Result<Object, List<ConstraintViolation>> failed = Validation.validate(invalidInherited);
        assertTrue(failed.isErr());
        assertEquals(2, failed.unwrapErr().size());
        assertTrue(failed.unwrapErr().stream().anyMatch(v -> "owner".equals(v.field())));
        assertTrue(failed.unwrapErr().stream().anyMatch(v -> "limit".equals(v.field())));

        final Object valid = ctor.newInstance("Alice", 50, 5);
        assertTrue(Validation.validate(valid).isOk());
      });
    }
  }

  @Test
  void validatesRuntimeSubclassThroughSuperclassLookup() throws Exception {
    final SourceFile base = SourceFile.of("app.BaseAccount", """
      package app;

      import io.iridium4j.validation.annotation.NotBlank;

      public class BaseAccount {
        @NotBlank
        private final String owner;

        public BaseAccount(final String owner) {
          this.owner = owner;
        }

        public String getOwner() {
          return this.owner;
        }

        public static BaseAccount runtimeSubclass(final String owner) {
          return new BaseAccount(owner) {
          };
        }
      }
      """);

    try (final CompilationResult result = CompilationTester.compile(new ValidationProcessor(), base)) {
      result.assertSucceeded();
      this.withCompiledValidators(result, "app.BaseAccount", () -> {
        final Class<?> baseClass = result.loadClass("app.BaseAccount");
        final var factory = baseClass.getMethod("runtimeSubclass", String.class);
        final Object proxyInstance = factory.invoke(null, "");
        assertNotEquals(baseClass, proxyInstance.getClass());
        assertEquals(baseClass, proxyInstance.getClass().getSuperclass());

        final Result<Object, List<ConstraintViolation>> failed = Validation.validate(proxyInstance);
        assertTrue(failed.isErr());
        assertEquals("owner", failed.unwrapErr().getFirst().field());

        final Object validProxy = factory.invoke(null, "Alice");
        assertTrue(Validation.validate(validProxy).isOk());
      });
    }
  }

  @Test
  void failsCompilationWhenConstrainedFieldIsInaccessibleWithoutGetter() {
    final SourceFile bad = SourceFile.of("app.HiddenField", """
      package app;

      import io.iridium4j.validation.annotation.NotBlank;

      public class HiddenField {
        @NotBlank
        private String secret;
      }
      """);

    try (final CompilationResult result = CompilationTester.compile(new ValidationProcessor(), bad)) {
      result.assertFailed();
      result.assertErrorContaining("is not accessible from the generated validator");
    }
  }

  @Test
  void enforcesConstraintsOnNestedMemberClassesAndRecords() throws Exception {
    final SourceFile outer = SourceFile.of("app.Container", """
      package app;

      import io.iridium4j.validation.annotation.Min;
      import io.iridium4j.validation.annotation.NotBlank;

      public class Container {
        public record MemberRecord(@NotBlank String title) {
        }

        public static class MemberClass {
          @Min(1)
          public int count;

          public MemberClass(final int count) {
            this.count = count;
          }
        }
      }
      """);
    final SourceFile api = SourceFile.of("app.ApiContract", """
      package app;

      import io.iridium4j.validation.annotation.NotBlank;

      public interface ApiContract {
        record CreateRequest(@NotBlank String name) {
        }
      }
      """);

    try (final CompilationResult result = CompilationTester.compile(new ValidationProcessor(), outer, api)) {
      result.assertSucceeded();
      result.assertGeneratedFile("app/gen/validation/Container_MemberRecordValidator.java");
      result.assertGeneratedFile("app/gen/validation/Container_MemberClassValidator.java");
      result.assertGeneratedFile("app/gen/validation/ApiContract_CreateRequestValidator.java");

      this.withCompiledValidators(result, "app.Container", () -> {
        final Class<?> memberRecord = result.loadClass("app.Container$MemberRecord");
        final Object badRecord = memberRecord.getDeclaredConstructor(String.class).newInstance(" ");
        assertTrue(Validation.validate(badRecord).isErr());

        final Class<?> memberClass = result.loadClass("app.Container$MemberClass");
        final Object badClass = memberClass.getDeclaredConstructor(int.class).newInstance(0);
        assertTrue(Validation.validate(badClass).isErr());

        final Class<?> apiReq = result.loadClass("app.ApiContract$CreateRequest");
        final Object badReq = apiReq.getDeclaredConstructor(String.class).newInstance("");
        assertTrue(Validation.validate(badReq).isErr());
      });
    }
  }

  @Test
  void failsCompilationWhenValidatedTypeOrEnclosingTypeIsNotPublic() {
    final SourceFile nonPublicType = SourceFile.of("app.PackagePrivateDto", """
      package app;

      import io.iridium4j.validation.annotation.NotBlank;

      class PackagePrivateDto {
        @NotBlank
        public String name;
      }
      """);

    try (final CompilationResult result = CompilationTester.compile(new ValidationProcessor(), nonPublicType)) {
      result.assertFailed();
      result.assertErrorContaining("Validated types and their enclosing types must be public");
    }

    final SourceFile nonPublicEnclosing = SourceFile.of("app.HiddenOuter", """
      package app;

      import io.iridium4j.validation.annotation.NotBlank;

      class HiddenOuter {
        public record Inner(@NotBlank String name) {
        }
      }
      """);

    try (final CompilationResult result = CompilationTester.compile(new ValidationProcessor(), nonPublicEnclosing)) {
      result.assertFailed();
      result.assertErrorContaining("Validated types and their enclosing types must be public");
    }

    final SourceFile unrelatedHelper = SourceFile.of("app.PlainHelper", """
      package app;

      class PlainHelper {
        String note;
      }
      """);
    final SourceFile validPublic = SourceFile.of("app.ValidDto", """
      package app;

      import io.iridium4j.validation.annotation.NotBlank;

      public record ValidDto(@NotBlank String name) {
      }
      """);

    try (final CompilationResult result = CompilationTester.compile(new ValidationProcessor(), unrelatedHelper, validPublic)) {
      result.assertSucceeded();
    }
  }

  @Test
  void cascadesValidationAcrossNestedDtosAndContainers() throws Exception {
    final SourceFile item = SourceFile.of("app.Item", """
      package app;

      import io.iridium4j.validation.annotation.NotBlank;

      public record Item(@NotBlank String sku) {
      }
      """);
    final SourceFile order = SourceFile.of("app.Order", """
      package app;

      import io.iridium4j.validation.Valid;
      import java.util.List;
      import java.util.Map;
      import java.util.Optional;

      public record Order(
        @Valid Item primary,
        List<@Valid Item> items,
        Item[] extras,
        Map<String, Item> byKey,
        Optional<Item> backup
      ) {
      }
      """);

    try (final CompilationResult result = CompilationTester.compile(new ValidationProcessor(), item, order)) {
      result.assertSucceeded();
      this.withCompiledValidators(result, "app.Order", () -> {
        final Class<?> itemClass = result.loadClass("app.Item");
        final Class<?> orderClass = result.loadClass("app.Order");
        final var itemCtor = itemClass.getDeclaredConstructor(String.class);

        final Object goodItem = itemCtor.newInstance("SKU-1");
        final Object badItem = itemCtor.newInstance("");
        final Object extrasArray = Array.newInstance(itemClass, 2);
        Array.set(extrasArray, 0, goodItem);
        Array.set(extrasArray, 1, badItem);

        final Map<String, Object> byKey = new LinkedHashMap<>();
        byKey.put("main", badItem);

        final var orderCtor = orderClass.getDeclaredConstructor(
          itemClass,
          List.class,
          extrasArray.getClass(),
          Map.class,
          Optional.class
        );
        final Object badOrder = orderCtor.newInstance(
          badItem,
          Arrays.asList(null, badItem),
          extrasArray,
          byKey,
          Optional.of(badItem)
        );

        final Result<Object, List<ConstraintViolation>> validated = Validation.validate(badOrder);
        assertTrue(validated.isErr());
        final List<String> fields = validated.unwrapErr().stream().map(ConstraintViolation::field).toList();
        assertTrue(fields.contains("primary.sku"), () -> "Got: " + fields);
        assertTrue(fields.contains("items[0]"), () -> "Got: " + fields);
        assertTrue(fields.contains("items[1].sku"), () -> "Got: " + fields);
        assertTrue(fields.contains("extras[1].sku"), () -> "Got: " + fields);
        assertTrue(fields.contains("byKey[main].sku"), () -> "Got: " + fields);
        assertTrue(fields.contains("backup.sku"), () -> "Got: " + fields);

        final Object okExtras = Array.newInstance(itemClass, 1);
        Array.set(okExtras, 0, goodItem);
        final Object okOrder = orderCtor.newInstance(
          goodItem,
          List.of(goodItem),
          okExtras,
          Map.of("main", goodItem),
          Optional.of(goodItem)
        );
        assertTrue(Validation.validate(okOrder).isOk());
      });
    }
  }

  @Test
  void redactsSensitiveFieldsAndPreservesNonSensitiveRejectedValues() throws Exception {
    final SourceFile login = SourceFile.of("app.LoginRequest", """
      package app;

      import io.iridium4j.validation.annotation.Sensitive;
      import io.iridium4j.validation.annotation.Size;

      public record LoginRequest(
        @Size(min = 5, max = 20) String username,
        @Size(min = 12, max = 64) String password,
        @Sensitive @Size(min = 8, max = 32) String recoveryCode,
        @Size(min = 10, max = 32) String apiKey,
        @Size(min = 6, max = 6) String userPin
      ) {
      }
      """);

    try (final CompilationResult result = CompilationTester.compile(new ValidationProcessor(), login)) {
      result.assertSucceeded();
      this.withCompiledValidators(result, "app.LoginRequest", () -> {
        final Class<?> loginClass = result.loadClass("app.LoginRequest");
        final Object req = loginClass
          .getDeclaredConstructor(String.class, String.class, String.class, String.class, String.class)
          .newInstance("bob", "short-pw", "rec-1", "key-1", "123");

        final Result<Object, List<ConstraintViolation>> validated = Validation.validate(req);
        assertTrue(validated.isErr());
        final Map<String, Object> rejectedByField = new LinkedHashMap<>();
        for (final ConstraintViolation violation : validated.unwrapErr()) {
          rejectedByField.put(violation.field(), violation.invalidValue());
        }

        assertEquals("bob", rejectedByField.get("username"));
        assertNull(rejectedByField.get("password"));
        assertNull(rejectedByField.get("recoveryCode"));
        assertNull(rejectedByField.get("apiKey"));
        assertNull(rejectedByField.get("userPin"));
      });
    }
  }

  @Test
  void escapeHtmlRejectsClassNonStringAndIntermediateClass() {
    final SourceFile onClass = SourceFile.of("app.ClassWithEscape", """
      package app;

      import io.iridium4j.validation.annotation.EscapeHtml;

      public class ClassWithEscape {
        @EscapeHtml
        public String bio;
      }
      """);

    try (final CompilationResult result = CompilationTester.compile(new ValidationProcessor(), onClass)) {
      result.assertFailed();
      result.assertErrorContaining("@EscapeHtml is only supported on record components");
    }

    final SourceFile nonString = SourceFile.of("app.NonStringEscape", """
      package app;

      import io.iridium4j.validation.annotation.EscapeHtml;

      public record NonStringEscape(@EscapeHtml int count) {
      }
      """);

    try (final CompilationResult result = CompilationTester.compile(new ValidationProcessor(), nonString)) {
      result.assertFailed();
      result.assertErrorContaining("@EscapeHtml can only be applied to java.lang.String components");
    }

    final SourceFile leaf = SourceFile.of("app.Leaf", """
      package app;

      import io.iridium4j.validation.annotation.EscapeHtml;

      public record Leaf(@EscapeHtml String bio) {
      }
      """);
    final SourceFile intermediate = SourceFile.of("app.IntermediateHolder", """
      package app;

      public class IntermediateHolder {
        public Leaf leaf;
      }
      """);
    final SourceFile root = SourceFile.of("app.RootRecord", """
      package app;

      public record RootRecord(IntermediateHolder holder) {
      }
      """);

    try (final CompilationResult result = CompilationTester.compile(new ValidationProcessor(), leaf, intermediate, root)) {
      result.assertFailed();
      result.assertErrorContaining("@EscapeHtml is only supported on record components");
    }
  }

  @Test
  void escapeHtmlRecursivelyEscapesNestedRecordsAndContainers() throws Exception {
    final SourceFile inner = SourceFile.of("app.Comment", """
      package app;

      import io.iridium4j.validation.annotation.EscapeHtml;

      public record Comment(@EscapeHtml String body) {
      }
      """);
    final SourceFile outer = SourceFile.of("app.ThreadPayload", """
      package app;

      import java.util.List;
      import java.util.Map;
      import java.util.Optional;
      import java.util.Set;

      public record ThreadPayload(
        String rawTitle,
        Comment pinned,
        List<Comment> comments,
        Comment[] extras,
        Set<Comment> unique,
        Map<String, Comment> byKey,
        Optional<Comment> featured
      ) {
      }
      """);

    try (final CompilationResult result = CompilationTester.compile(new ValidationProcessor(), inner, outer)) {
      result.assertSucceeded();
      this.withCompiledValidators(result, "app.ThreadPayload", () -> {
        final Class<?> commentClass = result.loadClass("app.Comment");
        final Class<?> threadClass = result.loadClass("app.ThreadPayload");
        final var commentCtor = commentClass.getDeclaredConstructor(String.class);
        final var bodyGetter = commentClass.getMethod("body");

        final Object xss = commentCtor.newInstance("<script>alert(1)</script>");
        final Object extras = Array.newInstance(commentClass, 1);
        Array.set(extras, 0, xss);

        final Set<Object> unique = new LinkedHashSet<>();
        unique.add(xss);

        final Map<String, Object> byKey = new LinkedHashMap<>();
        byKey.put("first", xss);

        final var threadCtor = threadClass.getDeclaredConstructor(
          String.class,
          commentClass,
          List.class,
          extras.getClass(),
          Set.class,
          Map.class,
          Optional.class
        );
        final Object payload = threadCtor.newInstance(
          "<b>raw</b>",
          xss,
          List.of(xss),
          extras,
          unique,
          byKey,
          Optional.of(xss)
        );

        final Object escaped = Validation.escape(payload);
        final String expected = "&lt;script&gt;alert(1)&lt;/script&gt;";
        assertEquals("<b>raw</b>", threadClass.getMethod("rawTitle").invoke(escaped));
        assertEquals(expected, bodyGetter.invoke(threadClass.getMethod("pinned").invoke(escaped)));

        final List<?> escapedList = (List<?>) threadClass.getMethod("comments").invoke(escaped);
        assertEquals(expected, bodyGetter.invoke(escapedList.getFirst()));

        final Object escapedExtras = threadClass.getMethod("extras").invoke(escaped);
        assertEquals(extras.getClass(), escapedExtras.getClass());
        assertEquals(expected, bodyGetter.invoke(Array.get(escapedExtras, 0)));

        final Set<?> escapedSet = (Set<?>) threadClass.getMethod("unique").invoke(escaped);
        assertEquals(expected, bodyGetter.invoke(escapedSet.iterator().next()));

        final Map<?, ?> escapedMap = (Map<?, ?>) threadClass.getMethod("byKey").invoke(escaped);
        assertEquals(expected, bodyGetter.invoke(escapedMap.get("first")));

        final Optional<?> escapedFeatured = (Optional<?>) threadClass.getMethod("featured").invoke(escaped);
        assertEquals(expected, bodyGetter.invoke(escapedFeatured.orElseThrow()));
      });
    }
  }

  @Test
  void duplicateSimpleNamesInDifferentPackagesCompileAndValidateIndependently() throws Exception {
    final SourceFile userA = SourceFile.of("pkg.a.User", """
      package pkg.a;

      import io.iridium4j.validation.annotation.NotBlank;

      public record User(@NotBlank String name) {
      }
      """);
    final SourceFile userB = SourceFile.of("pkg.b.User", """
      package pkg.b;

      import io.iridium4j.validation.annotation.Min;

      public record User(@Min(18) int age) {
      }
      """);

    try (final CompilationResult result = CompilationTester.compile(new ValidationProcessor(), userA, userB)) {
      result.assertSucceeded();
      result.assertGeneratedFile("pkg/a/gen/validation/UserValidator.java");
      result.assertGeneratedFile("pkg/b/gen/validation/UserValidator.java");

      this.withCompiledValidators(result, "pkg.a.User", () -> {
        final Class<?> classA = result.loadClass("pkg.a.User");
        final Class<?> classB = result.loadClass("pkg.b.User");

        assertTrue(Validation.validate(classA.getDeclaredConstructor(String.class).newInstance("")).isErr());
        assertTrue(Validation.validate(classA.getDeclaredConstructor(String.class).newInstance("Alice")).isOk());

        assertTrue(Validation.validate(classB.getDeclaredConstructor(int.class).newInstance(12)).isErr());
        assertTrue(Validation.validate(classB.getDeclaredConstructor(int.class).newInstance(21)).isOk());
      });
    }
  }

  private void withCompiledValidators(
    final CompilationResult result,
    final String probeClass,
    final ThrowingRunnable action
  ) throws Exception {
    final ClassLoader compiledLoader = result.loadClass(probeClass).getClassLoader();
    final ClassLoader previous = Thread.currentThread().getContextClassLoader();
    Thread.currentThread().setContextClassLoader(compiledLoader);
    Validation.reset();
    try {
      action.run();
    } finally {
      Validation.reset();
      Thread.currentThread().setContextClassLoader(previous);
    }
  }

  @FunctionalInterface
  private interface ThrowingRunnable {
    void run() throws Exception;
  }
}
