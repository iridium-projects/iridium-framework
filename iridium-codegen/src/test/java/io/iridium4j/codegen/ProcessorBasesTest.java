package io.iridium4j.codegen;

import io.iridium4j.codegen.model.Elements;
import io.iridium4j.codegen.model.MergedAnnotation;
import io.iridium4j.codegen.test.CompilationResult;
import io.iridium4j.codegen.test.CompilationTester;
import io.iridium4j.codegen.test.SourceFile;
import io.iridium4j.codegen.write.SourceWriter;
import io.iridium4j.forgery.expr.Expr;
import org.junit.jupiter.api.Test;

import javax.lang.model.element.ElementKind;
import javax.lang.model.element.TypeElement;
import javax.tools.Diagnostic;
import java.lang.annotation.Annotation;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public final class ProcessorBasesTest {

  @Target({ ElementType.TYPE, ElementType.ANNOTATION_TYPE })
  @Retention(RetentionPolicy.RUNTIME)
  public @interface EmitMarker {
    String label() default "default";
  }

  private static IsolatingTypeProcessor newGenerator() {
    return new IsolatingTypeProcessor() {
      @Override
      protected Class<? extends Annotation> triggerAnnotation() {
        return EmitMarker.class;
      }

      @Override
      protected void processType(
        final Processing processing,
        final TypeElement type,
        final MergedAnnotation annotation
      ) {
        final String pkg = Elements.packageOf(processing.elements(), type);
        final String generatedName = type.getSimpleName() + "Helper";
        final String label = annotation.string("label");
        SourceWriter.writeJava(processing, pkg, generatedName, "test-iso", cls -> {
          cls.method("label", m -> m.public_().static_().returns(String.class).body(b -> b.return_(Expr.lit(label))));
        }, type);
      }
    };
  }

  @Test
  void isolatingAndAggregatingProcessorsCooperateAcrossRounds() {
    final IsolatingTypeProcessor generator = newGenerator();

    final AggregatingProcessor aggregator = new AggregatingProcessor() {
      private final List<String> seen = new ArrayList<>();

      @Override
      public Set<String> getSupportedAnnotationTypes() {
        return Set.of("*");
      }

      @Override
      protected void collect(final Processing processing) {
        for (final TypeElement type : Elements.allTypes(processing.round(), ElementKind.CLASS)) {
          if (this.markProcessed(type)) {
            this.seen.add(type.getSimpleName().toString());
            this.addOrigin(type);
          }
        }
      }

      @Override
      protected void write(final Processing processing) {
        if (!this.hasOrigins()) {
          return;
        }
        processing.messager().printMessage(Diagnostic.Kind.WARNING, "aggregated:" + String.join(",", this.seen));
        final String joined = String.join(",", this.seen);
        SourceWriter.writeJava(processing, "app.gen", "CollectedSummary", "test-agg", cls -> {
          cls.implements_(Supplier.class);
          cls.method("get", m -> m.public_().overrides().returns(Object.class).body(b -> b.return_(Expr.lit(joined))));
        }, this.originsArray());
        SourceWriter.writeService(processing.filer(), Supplier.class, "app.gen.CollectedSummary", this.originsArray());
      }
    };

    try (final CompilationResult result = CompilationTester.compile(
      List.of(generator, aggregator),
      List.of(),
      List.of(
        SourceFile.of("app.ComposedMarker", """
          package app;
          import io.iridium4j.codegen.AliasFor;
          import io.iridium4j.codegen.ProcessorBasesTest.EmitMarker;
          import java.lang.annotation.*;
          @Target(ElementType.TYPE)
          @Retention(RetentionPolicy.RUNTIME)
          @EmitMarker
          public @interface ComposedMarker {
            @AliasFor(annotation = EmitMarker.class, attribute = "label")
            String value() default "composed";
          }
          """),
        SourceFile.of("app.Sample", """
          package app;
          @ComposedMarker("hello")
          public class Sample {}
          """)
      )
    )) {
      result.assertSucceeded();
      result.assertWarningContaining("SampleHelper");

      final String helperSource = result.readGeneratedSourceByName("SampleHelper");
      assertTrue(helperSource.contains("return \"hello\";"), helperSource);
      assertFalse(helperSource.contains("date = \""), helperSource);

      @SuppressWarnings("rawtypes")
      final List<Supplier> providers = result.loadServices(Supplier.class);
      assertEquals(1, providers.size());
      final String summary = providers.getFirst().get().toString();
      assertTrue(summary.contains("Sample"), summary);
      assertTrue(summary.contains("SampleHelper"), summary);
    }

    try (final CompilationResult timestamped = CompilationTester.compile(
      List.of(newGenerator()),
      List.of("-Airidium.codegen.timestamps=true"),
      List.of(SourceFile.of("app.Stamped", """
        package app;
        import io.iridium4j.codegen.ProcessorBasesTest.EmitMarker;
        @EmitMarker(label = "stamped")
        public class Stamped {}
        """))
    )) {
      timestamped.assertSucceeded();
      final String source = timestamped.readGeneratedSourceByName("StampedHelper.java");
      assertTrue(source.contains("date = \""), source);
    }
  }
}
