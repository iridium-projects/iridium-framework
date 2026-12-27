package io.iridium4j.codegen.test;

import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.Processor;
import io.iridium4j.codegen.ServiceProcessor;
import io.iridium4j.codegen.model.Elements;
import io.iridium4j.codegen.write.Registrar;
import org.junit.jupiter.api.Test;

import javax.lang.model.element.ElementKind;
import javax.lang.model.element.TypeElement;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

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
  void appliesCodegenScopeOptionToGeneratedPackages() {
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
        List.of("-A" + Elements.CODEGEN_SCOPE_OPTION + "=test"),
        app)) {
      result.assertSucceeded();
      result.assertGeneratedFile("com/example/demo/gen/test/bean/SampleRegistrarGenerated.java");
      final String source = result.readGeneratedFile("com/example/demo/gen/test/bean/SampleRegistrarGenerated.java");
      assertTrue(source.contains("package com.example.demo.gen.test.bean;"));
      assertTrue(source.contains("register(String first, Integer second)"));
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
