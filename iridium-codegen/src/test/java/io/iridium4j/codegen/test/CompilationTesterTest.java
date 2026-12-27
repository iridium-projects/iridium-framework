package io.iridium4j.codegen.test;

import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.Processor;
import io.iridium4j.codegen.ServiceProcessor;
import io.iridium4j.codegen.model.Elements;
import io.iridium4j.codegen.write.Registrar;
import org.junit.jupiter.api.Test;

import javax.lang.model.element.ElementKind;
import javax.lang.model.element.TypeElement;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public final class CompilationTesterTest {

  @Test
  void compilesServiceProviderAndInspectsGeneratedMetaInf() {
    final SourceFile contract = SourceFile.of("sample.Greeter", """
        package sample;

        public interface Greeter {
          String greet();
        }
        """);
    final SourceFile provider = SourceFile.of("sample.HelloGreeter", """
        package sample;

        import io.iridium4j.codegen.ServiceProvider;

        @ServiceProvider
        public final class HelloGreeter implements Greeter {
          @Override
          public String greet() {
            return "hello";
          }
        }
        """);

    try (final CompilationResult result = CompilationTester.compile(new ServiceProcessor(), contract, provider)) {
      result.assertSucceeded();
      result.assertGeneratedFile("META-INF/services/sample.Greeter");
      final String serviceFile = result.readGeneratedFile("META-INF/services/sample.Greeter");
      assertTrue(serviceFile.contains("sample.HelloGreeter"));
    }
  }

  @Test
  void appliesCodegenScopeOptionToGeneratedPackages() throws Exception {
    final SourceFile app = SourceFile.of("com.example.demo.Sample", """
        package com.example.demo;

        public final class Sample {
        }
        """);

    final Processor scopedProcessor = new Processor() {
      private final List<TypeElement> seen = new ArrayList<>();

      @Override
      public Set<String> getSupportedAnnotationTypes() {
        return Set.of("*");
      }

      @Override
      protected void process(final Processing processing) {
        this.seen.addAll(Elements.rootTypes(processing.round(), ElementKind.CLASS));
      }

      @Override
      protected void finish(final Processing processing) {
        if (this.seen.isEmpty()) {
          return;
        }
        final Registrar registrar = Registrar.of(
            "SampleRegistrarGenerated",
            TwoArgContract.class,
            String.class,
            "first",
            Integer.class,
            "second",
            "test-author"
        );
        final String pkg = Elements.generatedPackage(processing, this.seen, "bean");
        registrar.write(processing.filer(), pkg, this.seen.toArray(TypeElement[]::new));
      }
    };

    try (final CompilationResult result = CompilationTester.compile(
        scopedProcessor,
        List.of(
          "-A" + Elements.CODEGEN_SCOPE_OPTION + "=test",
          "-A" + Elements.CODEGEN_MODULE_OPTION + "=:demo-app"
        ),
        app)) {
      result.assertSucceeded();
      final Path generated = findSingleGeneratedJava(result.sourcesDir(), "SampleRegistrarGenerated.java");
      final String relative = result.sourcesDir().relativize(generated).toString().replace('\\', '/');
      assertTrue(
        relative.matches("com/example/demo/gen/test/demo_app_[0-9a-f]{8}/bean/SampleRegistrarGenerated\\.java"),
        relative
      );
      final String source = result.readGeneratedFile(relative);
      assertTrue(source.contains("register(String first, Integer second)"));
    }
  }

  @Test
  void disambiguatesTwoModulesSharingCommonPrefixWithoutCollisions() throws Exception {
    final SourceFile moduleA = SourceFile.of("com.acme.alpha.AlphaService", """
        package com.acme.alpha;

        public final class AlphaService {
        }
        """);
    final SourceFile moduleA2 = SourceFile.of("com.acme.common.AlphaHelper", """
        package com.acme.common;

        public final class AlphaHelper {
        }
        """);
    final SourceFile moduleB = SourceFile.of("com.acme.beta.BetaService", """
        package com.acme.beta;

        public final class BetaService {
        }
        """);
    final SourceFile moduleB2 = SourceFile.of("com.acme.shared.BetaHelper", """
        package com.acme.shared;

        public final class BetaHelper {
        }
        """);

    try (
      final CompilationResult resultA = CompilationTester.compile(registrarProcessor(), moduleA, moduleA2);
      final CompilationResult resultB = CompilationTester.compile(registrarProcessor(), moduleB, moduleB2)
    ) {
      resultA.assertSucceeded();
      resultB.assertSucceeded();
      final String relA = resultA.sourcesDir()
        .relativize(findSingleGeneratedJava(resultA.sourcesDir(), "SampleRegistrarGenerated.java"))
        .toString()
        .replace('\\', '/');
      final String relB = resultB.sourcesDir()
        .relativize(findSingleGeneratedJava(resultB.sourcesDir(), "SampleRegistrarGenerated.java"))
        .toString()
        .replace('\\', '/');
      assertTrue(relA.matches("com/acme/gen/_m[0-9a-f]{8}/bean/SampleRegistrarGenerated\\.java"), relA);
      assertTrue(relB.matches("com/acme/gen/_m[0-9a-f]{8}/bean/SampleRegistrarGenerated\\.java"), relB);
      assertNotEquals(relA, relB);
    }
  }

  @Test
  void reportsUncaughtProcessorExceptionAsCompilerError() {
    final SourceFile app = SourceFile.of("sample.Trigger", """
        package sample;

        public final class Trigger {
        }
        """);

    final Processor exploding = new ExplodingProcessor();
    try (final CompilationResult result = CompilationTester.compile(exploding, app)) {
      result.assertFailed();
      result.assertErrorContaining("Iridium annotation processor ExplodingProcessor failed");
      result.assertErrorContaining("simulated failure");
    }
  }

  private static Processor registrarProcessor() {
    return new Processor() {
      private final List<TypeElement> seen = new ArrayList<>();

      @Override
      public Set<String> getSupportedAnnotationTypes() {
        return Set.of("*");
      }

      @Override
      protected void process(final Processing processing) {
        this.seen.addAll(Elements.rootTypes(processing.round(), ElementKind.CLASS));
      }

      @Override
      protected void finish(final Processing processing) {
        if (this.seen.isEmpty()) {
          return;
        }
        final Registrar registrar = Registrar.of(
          "SampleRegistrarGenerated",
          TwoArgContract.class,
          String.class,
          "first",
          Integer.class,
          "second",
          "test-author"
        );
        final String pkg = Elements.generatedPackage(processing, this.seen, "bean");
        registrar.write(processing.filer(), pkg, this.seen.toArray(TypeElement[]::new));
      }
    };
  }

  private static Path findSingleGeneratedJava(final Path sourcesDir, final String fileName) throws Exception {
    try (final Stream<Path> paths = Files.walk(sourcesDir)) {
      final List<Path> matches = paths
        .filter(path -> Files.isRegularFile(path) && path.getFileName().toString().equals(fileName))
        .toList();
      assertEquals(1, matches.size(), () -> "Expected one " + fileName + " but found " + matches);
      return matches.getFirst();
    }
  }

  private static final class ExplodingProcessor extends Processor {

    @Override
    public Set<String> getSupportedAnnotationTypes() {
      return Set.of("*");
    }

    @Override
    protected void process(final Processing processing) {
      throw new IllegalStateException("simulated failure");
    }
  }

  @Test
  void reportsCompilationFailuresClearly() {
    final SourceFile broken = SourceFile.of("sample.Broken", """
        package sample;

        public final class Broken {
          int x = "not an int";
        }
        """);

    try (final CompilationResult result = CompilationTester.compile(new ServiceProcessor(), broken)) {
      result.assertFailed();
      result.assertErrorContaining("incompatible types");
      assertThrows(AssertionError.class, result::assertSucceeded);
    }
  }

  public interface TwoArgContract {
    void register(String first, Integer second);
  }
}
