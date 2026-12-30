package io.iridium4j.codegen.model;

import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.Processor;
import io.iridium4j.codegen.test.CompilationResult;
import io.iridium4j.codegen.test.CompilationTester;
import io.iridium4j.codegen.test.SourceFile;
import org.junit.jupiter.api.Test;

import javax.lang.model.element.ElementKind;
import javax.lang.model.element.TypeElement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class MergedAnnotationsTest {

  @Test
  void resolvesMultiHopAliasForRepeatableCyclesAndTypeHierarchy() {
    final AtomicReference<String> resolvedPath = new AtomicReference<>();
    final AtomicReference<List<String>> resolvedRoles = new AtomicReference<>();
    final AtomicReference<List<String>> repeatedNames = new AtomicReference<>();
    final AtomicReference<Boolean> cyclePresent = new AtomicReference<>();
    final AtomicReference<Boolean> inheritedPresent = new AtomicReference<>();
    final AtomicReference<String> sameAttrAliasName = new AtomicReference<>();

    final Processor inspector = new Processor() {
      @Override
      public Set<String> getSupportedAnnotationTypes() {
        return Set.of("*");
      }

      @Override
      protected void process(final Processing processing) {
        for (final TypeElement type : Elements.allTypes(processing.round(), ElementKind.CLASS)) {
          final String simple = type.getSimpleName().toString();
          if ("AdminEndpoint".equals(simple)) {
            final MergedAnnotations direct = MergedAnnotations.from(processing, type);
            final Optional<MergedAnnotation> base = direct.get("test.BaseEndpoint");
            base.ifPresent(ann -> {
              resolvedPath.set(ann.string("path"));
              resolvedRoles.set(ann.strings("roles"));
            });
            final List<String> names = new ArrayList<>();
            for (final MergedAnnotation tag : direct.all("test.Tag")) {
              names.add(tag.string("name"));
            }
            repeatedNames.set(names);
            cyclePresent.set(direct.isPresent("test.CycleA") && direct.isPresent("test.CycleB"));
            sameAttrAliasName.set(direct.get("test.AliasPair").map(a -> a.string("name")).orElse(""));

            final MergedAnnotations hierarchy = MergedAnnotations.from(
              processing, type, MergedAnnotations.SearchStrategy.TYPE_HIERARCHY
            );
            inheritedPresent.set(hierarchy.isPresent("test.SuperMarker"));
          }
        }
      }
    };

    try (final CompilationResult result = CompilationTester.compile(
      inspector,
      SourceFile.of("test.BaseEndpoint", """
        package test;
        import java.lang.annotation.*;
        @Target({ElementType.TYPE, ElementType.ANNOTATION_TYPE})
        @Retention(RetentionPolicy.RUNTIME)
        public @interface BaseEndpoint {
          String path() default "/";
          String[] roles() default {};
        }
        """),
      SourceFile.of("test.ApiV1", """
        package test;
        import io.iridium4j.codegen.AliasFor;
        import java.lang.annotation.*;
        @Target({ElementType.TYPE, ElementType.ANNOTATION_TYPE})
        @Retention(RetentionPolicy.RUNTIME)
        @BaseEndpoint(roles = {"USER"})
        public @interface ApiV1 {
          @AliasFor(annotation = BaseEndpoint.class, attribute = "path")
          String prefix() default "/v1";
          @AliasFor(annotation = BaseEndpoint.class, attribute = "roles")
          String[] requiredRoles() default {"USER"};
        }
        """),
      SourceFile.of("test.AdminApi", """
        package test;
        import io.iridium4j.codegen.AliasFor;
        import java.lang.annotation.*;
        @Target({ElementType.TYPE, ElementType.ANNOTATION_TYPE})
        @Retention(RetentionPolicy.RUNTIME)
        @ApiV1(requiredRoles = {"ADMIN"})
        public @interface AdminApi {
          @AliasFor(annotation = ApiV1.class, attribute = "prefix")
          String value() default "/v1/admin";
        }
        """),
      SourceFile.of("test.Tags", """
        package test;
        import java.lang.annotation.*;
        @Target({ElementType.TYPE, ElementType.ANNOTATION_TYPE})
        @Retention(RetentionPolicy.RUNTIME)
        public @interface Tags {
          Tag[] value();
        }
        """),
      SourceFile.of("test.Tag", """
        package test;
        import java.lang.annotation.*;
        @Target({ElementType.TYPE, ElementType.ANNOTATION_TYPE})
        @Retention(RetentionPolicy.RUNTIME)
        @Repeatable(Tags.class)
        public @interface Tag {
          String name();
        }
        """),
      SourceFile.of("test.CycleA", """
        package test;
        import java.lang.annotation.*;
        @Target({ElementType.TYPE, ElementType.ANNOTATION_TYPE})
        @Retention(RetentionPolicy.RUNTIME)
        @CycleB
        public @interface CycleA {}
        """),
      SourceFile.of("test.CycleB", """
        package test;
        import java.lang.annotation.*;
        @Target({ElementType.TYPE, ElementType.ANNOTATION_TYPE})
        @Retention(RetentionPolicy.RUNTIME)
        @CycleA
        public @interface CycleB {}
        """),
      SourceFile.of("test.AliasPair", """
        package test;
        import io.iridium4j.codegen.AliasFor;
        import java.lang.annotation.*;
        @Target(ElementType.TYPE)
        @Retention(RetentionPolicy.RUNTIME)
        public @interface AliasPair {
          @AliasFor("name") String value() default "";
          @AliasFor("value") String name() default "";
        }
        """),
      SourceFile.of("test.SuperMarker", """
        package test;
        import java.lang.annotation.*;
        @Target(ElementType.TYPE)
        @Retention(RetentionPolicy.RUNTIME)
        public @interface SuperMarker {}
        """),
      SourceFile.of("test.BaseContract", """
        package test;
        @SuperMarker
        public interface BaseContract {}
        """),
      SourceFile.of("test.AdminEndpoint", """
        package test;
        @AdminApi("/v1/admin/users")
        @Tag(name = "users")
        @Tag(name = "admin")
        @CycleA
        @AliasPair("paired-value")
        public class AdminEndpoint implements BaseContract {}
        """)
    )) {
      result.assertSucceeded();
      assertEquals("/v1/admin/users", resolvedPath.get());
      assertEquals(List.of("ADMIN"), resolvedRoles.get());
      assertEquals(List.of("users", "admin"), repeatedNames.get());
      assertTrue(Boolean.TRUE.equals(cyclePresent.get()));
      assertTrue(Boolean.TRUE.equals(inheritedPresent.get()));
      assertEquals("paired-value", sameAttrAliasName.get());
    }
  }

  @Test
  void preservesExplicitMetaAnnotationValueWhenOuterAliasIsNotSetAndMatchesTargetDefault() {
    final AtomicReference<String> keptPath = new AtomicReference<>();
    final AtomicReference<String> overriddenPath = new AtomicReference<>();

    final Processor inspector = new Processor() {
      @Override
      public Set<String> getSupportedAnnotationTypes() {
        return Set.of("*");
      }

      @Override
      protected void process(final Processing processing) {
        for (final TypeElement type : Elements.allTypes(processing.round(), ElementKind.CLASS)) {
          final MergedAnnotations merged = MergedAnnotations.from(processing, type);
          final String simple = type.getSimpleName().toString();
          if ("Defaulted".equals(simple)) {
            keptPath.set(merged.get("test.Endpoint").map(a -> a.string("value")).orElse(""));
          } else if ("Overridden".equals(simple)) {
            overriddenPath.set(merged.get("test.Endpoint").map(a -> a.string("value")).orElse(""));
          }
        }
      }
    };

    try (final CompilationResult result = CompilationTester.compile(
      inspector,
      SourceFile.of("test.Endpoint", """
        package test;
        import java.lang.annotation.*;
        @Target({ElementType.TYPE, ElementType.ANNOTATION_TYPE})
        @Retention(RetentionPolicy.RUNTIME)
        public @interface Endpoint {
          String value() default "";
        }
        """),
      SourceFile.of("test.V1Endpoint", """
        package test;
        import io.iridium4j.codegen.AliasFor;
        import java.lang.annotation.*;
        @Target({ElementType.TYPE, ElementType.ANNOTATION_TYPE})
        @Retention(RetentionPolicy.RUNTIME)
        @Endpoint("/v1")
        public @interface V1Endpoint {
          @AliasFor(annotation = Endpoint.class, attribute = "value")
          String value() default "";
        }
        """),
      SourceFile.of("test.Defaulted", """
        package test;
        @V1Endpoint
        public class Defaulted {}
        """),
      SourceFile.of("test.Overridden", """
        package test;
        @V1Endpoint("/v1/items")
        public class Overridden {}
        """)
    )) {
      result.assertSucceeded();
      assertEquals("/v1", keptPath.get());
      assertEquals("/v1/items", overriddenPath.get());
      assertFalse(result.warningMessages().contains("ERROR"));
    }
  }
}
