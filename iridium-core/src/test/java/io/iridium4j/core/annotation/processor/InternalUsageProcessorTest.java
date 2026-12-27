package io.iridium4j.core.annotation.processor;

import io.iridium4j.codegen.Generated;
import io.iridium4j.core.processor.Mirrors;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreePath;
import com.sun.source.util.Trees;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.annotation.processing.Messager;
import javax.annotation.processing.ProcessingEnvironment;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.PackageElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.util.Elements;
import javax.tools.*;
import java.lang.reflect.Field;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

final class InternalUsageProcessorTest {

  @Test
  void warnsOnExternalInternalUsage() {
    final ProcessingEnvironment environment = environment("com.example");
    final Trees trees = mock(Trees.class);
    final InternalUsageProcessor processor = processor(environment, trees);
    assertEquals(SourceVersion.latestSupported(), processor.getSupportedSourceVersion());
    assertEquals(Set.of("*"), processor.getSupportedAnnotationTypes());

    final Element root = mock(Element.class);
    when(root.getAnnotation(Generated.class)).thenAnswer(invocation -> null);
    final TreePath path = parsed("package com.example; class Use { io.iridium4j.core.annotation.Internal internal; }");
    when(trees.getPath(root)).thenAnswer(invocation -> path);
    final TypeElement internal = mock(TypeElement.class);
    when(internal.getQualifiedName()).thenAnswer(invocation -> Mirrors.name("io.iridium4j.core.annotation.Internal"));
    when(internal.getAnnotation(io.iridium4j.core.annotation.Internal.class)).thenAnswer(invocation -> internalMarker());
    when(trees.getElement(org.mockito.ArgumentMatchers.any())).thenAnswer(invocation -> internal);

    final RoundEnvironment round = mock(RoundEnvironment.class);
    when(round.processingOver()).thenAnswer(invocation -> false);
    when(round.getRootElements()).thenAnswer(invocation -> Set.of(root));
    assertFalse(processor.process(Set.of(), round));
    verify(environment.getMessager()).printMessage(
      org.mockito.ArgumentMatchers.eq(Diagnostic.Kind.WARNING),
      org.mockito.ArgumentMatchers.contains("internal type"),
      org.mockito.ArgumentMatchers.eq(root));
  }

  @Test
  void skipsAllowedGeneratedMissingAndFinishedRounds() {
    final ProcessingEnvironment environment = environment("io.iridium4j.other");
    final Trees trees = mock(Trees.class);
    final InternalUsageProcessor processor = processor(environment, trees);
    final Element allowed = mock(Element.class);
    when(trees.getPath(allowed)).thenAnswer(invocation -> parsed("package io.iridium4j.other; class Local {}"));
    final Element generated = mock(Element.class);
    when(generated.getAnnotation(Generated.class)).thenAnswer(invocation -> generated());
    final Element missing = mock(Element.class);
    when(missing.getAnnotation(Generated.class)).thenAnswer(invocation -> null);
    when(trees.getPath(missing)).thenAnswer(invocation -> null);
    final RoundEnvironment round = mock(RoundEnvironment.class);
    when(round.processingOver()).thenAnswer(invocation -> false);
    when(round.getRootElements()).thenAnswer(invocation -> Set.of(allowed, generated, missing));
    assertFalse(processor.process(Set.of(), round));

    when(round.processingOver()).thenAnswer(invocation -> true);
    assertFalse(processor.process(Set.of(), round));

    final InternalUsageProcessor unresolved = new InternalUsageProcessor();
    unresolved.init(mock(ProcessingEnvironment.class));
    assertFalse(unresolved.process(Set.of(), round));
  }

  @Test
  void unwrapsDelegatesUntilTreesResolve() {
    final ProcessingEnvironment inner = environment("com.example");
    final ProcessingEnvironment middle = new Delegating(inner);
    final ProcessingEnvironment outer = new Delegating(middle);
    final Broken broken = new Broken(outer);
    final InternalUsageProcessor processor = new InternalUsageProcessor();
    processor.init(broken);
    final RoundEnvironment round = mock(RoundEnvironment.class);
    when(round.processingOver()).thenAnswer(invocation -> true);
    assertFalse(processor.process(Set.of(), round));

    final InternalUsageProcessor stuck = new InternalUsageProcessor();
    final InternalUsageProcessor nullDelegate = new InternalUsageProcessor();
    nullDelegate.init(new Delegating(null));
    assertFalse(nullDelegate.process(Set.of(), round));
    final InternalUsageProcessor sealed = new InternalUsageProcessor();
    sealed.init(new Sealed("delegate"));
    assertFalse(sealed.process(Set.of(), round));
    final InternalUsageProcessor plain = new InternalUsageProcessor();
    plain.init(new Plain());
    assertFalse(plain.process(Set.of(), round));
  }

  @Test
  void compilesRecordsWithCompactAndCanonicalConstructorsAndWarnsOnInternalUsage(@TempDir final Path root) throws Exception {
    final Path src = Files.createDirectories(root.resolve("src/com/example"));
    final Path classes = Files.createDirectories(root.resolve("classes"));

    final Path compactRecord = src.resolve("CompactRecord.java");
    Files.writeString(compactRecord, """
        package com.example;

        public record CompactRecord(String name) {
          public CompactRecord {
            if (name == null || name.isBlank()) {
              throw new IllegalArgumentException("name required");
            }
          }
        }
        """);

    final Path canonicalRecord = src.resolve("CanonicalRecord.java");
    Files.writeString(canonicalRecord, """
        package com.example;

        public record CanonicalRecord(int count) {
          public CanonicalRecord(final int count) {
            this.count = Math.max(0, count);
          }
        }
        """);

    final Path internalUsingRecord = src.resolve("InternalUsingRecord.java");
    Files.writeString(internalUsingRecord, """
        package com.example;

        import io.iridium4j.core.util.PathUtils;

        public record InternalUsingRecord(String path) {
          public InternalUsingRecord {
            path = PathUtils.normalize(path);
          }
        }
        """);

    final JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
    final DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
    final String classpath = System.getProperty("java.class.path");
    final List<String> options = List.of("-classpath", classpath, "-d", classes.toString());

    try (StandardJavaFileManager files = compiler.getStandardFileManager(diagnostics, null, StandardCharsets.UTF_8)) {
      final Iterable<? extends JavaFileObject> units = files.getJavaFileObjects(
        compactRecord.toFile(),
        canonicalRecord.toFile(),
        internalUsingRecord.toFile()
      );
      final JavaCompiler.CompilationTask task = compiler.getTask(null, files, diagnostics, options, null, units);
      task.setProcessors(List.of(new InternalUsageProcessor()));
      final boolean succeeded = task.call();
      assertTrue(succeeded, () -> diagnostics.getDiagnostics().toString());
    }

    final List<Diagnostic<? extends JavaFileObject>> errors = diagnostics.getDiagnostics().stream()
      .filter(d -> d.getKind() == Diagnostic.Kind.ERROR)
      .toList();
    final List<Diagnostic<? extends JavaFileObject>> warnings = diagnostics.getDiagnostics().stream()
      .filter(d -> d.getKind() == Diagnostic.Kind.WARNING)
      .filter(d -> d.getMessage(Locale.ROOT).contains("Usage of internal type"))
      .toList();

    assertEquals(0, errors.size(), () -> errors.toString());
    assertEquals(1, warnings.size(), () -> warnings.toString());
    assertTrue(warnings.getFirst().getMessage(Locale.ROOT).contains("io.iridium4j.core.util.PathUtils"));
  }

  private static TreePath parsed(final String source) {
    final JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
    final JavaFileObject file = new SimpleJavaFileObject(URI.create("string:///Use.java"), JavaFileObject.Kind.SOURCE) {
      @Override
      public CharSequence getCharContent(final boolean ignoreEncodingErrors) {
        return source;
      }
    };
    final JavacTask task = (JavacTask) compiler.getTask(null, null, null, java.util.List.of(), null, java.util.List.of(file));
    try {
      final CompilationUnitTree unit = task.parse().iterator().next();
      return new TreePath(unit);
    } catch (final java.io.IOException e) {
      throw new IllegalStateException(e);
    }
  }

  private static InternalUsageProcessor processor(final ProcessingEnvironment environment, final Trees trees) {
    final InternalUsageProcessor processor = new InternalUsageProcessor();
    processor.init(environment);
    try {
      final Field field = InternalUsageProcessor.class.getDeclaredField("trees");
      field.setAccessible(true);
      field.set(processor, trees);
    } catch (final ReflectiveOperationException e) {
      throw new IllegalStateException(e);
    }
    return processor;
  }

  private static ProcessingEnvironment environment(final String pkg) {
    final ProcessingEnvironment environment = mock(ProcessingEnvironment.class);
    final Elements elements = mock(Elements.class);
    final Messager messager = mock(Messager.class);
    when(environment.getElementUtils()).thenAnswer(invocation -> elements);
    when(environment.getMessager()).thenAnswer(invocation -> messager);
    when(environment.getLocale()).thenAnswer(invocation -> Locale.ROOT);
    when(environment.getOptions()).thenAnswer(invocation -> Map.of());
    when(environment.getSourceVersion()).thenAnswer(invocation -> SourceVersion.latestSupported());
    when(elements.getPackageOf(org.mockito.ArgumentMatchers.any())).thenAnswer(invocation -> {
      final PackageElement pack = mock(PackageElement.class);
      when(pack.getQualifiedName()).thenAnswer(ignored -> Mirrors.name(pkg));
      return pack;
    });
    return environment;
  }

  private static io.iridium4j.core.annotation.Internal internalMarker() {
    return new io.iridium4j.core.annotation.Internal() {
      @Override
      public Class<? extends java.lang.annotation.Annotation> annotationType() {
        return io.iridium4j.core.annotation.Internal.class;
      }
    };
  }

  private static Generated generated() {
    return new Generated() {
      @Override
      public String author() {
        return "";
      }

      @Override
      public String date() {
        return "";
      }

      @Override
      public Class<? extends java.lang.annotation.Annotation> annotationType() {
        return Generated.class;
      }
    };
  }

  private static class Delegating implements ProcessingEnvironment {
    private final ProcessingEnvironment delegate;

    private Delegating(final ProcessingEnvironment delegate) {
      this.delegate = delegate;
    }

    @Override
    public Map<String, String> getOptions() {
      return Map.of();
    }

    @Override
    public Messager getMessager() {
      return mock(Messager.class);
    }

    @Override
    public javax.annotation.processing.Filer getFiler() {
      return mock(javax.annotation.processing.Filer.class);
    }

    @Override
    public Elements getElementUtils() {
      return mock(Elements.class);
    }

    @Override
    public javax.lang.model.util.Types getTypeUtils() {
      return mock(javax.lang.model.util.Types.class);
    }

    @Override
    public SourceVersion getSourceVersion() {
      return SourceVersion.latestSupported();
    }

    @Override
    public Locale getLocale() {
      return Locale.ROOT;
    }
  }

  private static final class Broken extends Delegating {
    private Broken(final ProcessingEnvironment delegate) {
      super(delegate);
    }
  }

  private static final class Sealed implements ProcessingEnvironment {
    @SuppressWarnings("unused")
    private final String delegate;

    private Sealed(final String delegate) {
      this.delegate = delegate;
    }

    @Override
    public Map<String, String> getOptions() {
      return Map.of();
    }

    @Override
    public Messager getMessager() {
      return mock(Messager.class);
    }

    @Override
    public javax.annotation.processing.Filer getFiler() {
      return mock(javax.annotation.processing.Filer.class);
    }

    @Override
    public Elements getElementUtils() {
      return mock(Elements.class);
    }

    @Override
    public javax.lang.model.util.Types getTypeUtils() {
      return mock(javax.lang.model.util.Types.class);
    }

    @Override
    public SourceVersion getSourceVersion() {
      return SourceVersion.latestSupported();
    }

    @Override
    public Locale getLocale() {
      return Locale.ROOT;
    }
  }

  private static final class Plain implements ProcessingEnvironment {
    @Override
    public Map<String, String> getOptions() {
      return Map.of();
    }

    @Override
    public Messager getMessager() {
      return mock(Messager.class);
    }

    @Override
    public javax.annotation.processing.Filer getFiler() {
      return mock(javax.annotation.processing.Filer.class);
    }

    @Override
    public Elements getElementUtils() {
      return mock(Elements.class);
    }

    @Override
    public javax.lang.model.util.Types getTypeUtils() {
      return mock(javax.lang.model.util.Types.class);
    }

    @Override
    public SourceVersion getSourceVersion() {
      return SourceVersion.latestSupported();
    }

    @Override
    public Locale getLocale() {
      return Locale.ROOT;
    }
  }
}
