package io.iridium4j.config;

import io.iridium4j.codegen.test.CompilationResult;
import io.iridium4j.codegen.test.CompilationTester;
import io.iridium4j.codegen.test.SourceFile;
import io.iridium4j.config.test.ConfigContextCustomizer;
import io.iridium4j.config.test.TestProperty;
import io.iridium4j.core.context.ApplicationContext;
import io.iridium4j.core.processor.bean.BeanProcessor;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class EnvironmentIsolationTest {

  @Test
  void concurrentContextsIsolateEnvironmentsWithoutTouchingStaticConfig() {
    Config.reset();
    try (final ApplicationContext alpha = ApplicationContext.builder()
            .lifecycles(false)
            .property("demo.name", "alpha")
            .property("demo.count", "10")
            .start();
        final ApplicationContext beta = ApplicationContext.builder()
            .lifecycles(false)
            .property("demo.name", "beta")
            .property("demo.count", "20")
            .start()) {
      final Environment alphaEnv = alpha.get(Environment.class);
      final Environment betaEnv = beta.get(Environment.class);

      assertEquals("alpha", alphaEnv.string("demo.name").unwrap());
      assertEquals(10, alphaEnv.integer("demo.count").unwrap());
      assertEquals("beta", betaEnv.string("demo.name").unwrap());
      assertEquals(20, betaEnv.integer("demo.count").unwrap());

      assertEquals("alpha", Environment.resolve(alpha.beans()).string("demo.name").unwrap());
      assertEquals("beta", Environment.resolve(beta.beans()).string("demo.name").unwrap());
      assertNull(Config.find("demo.name"));
    } finally {
      Config.reset();
    }
  }

  @Test
  void inMemoryEnvironmentReadsScalarsListsAndMaps() {
    final Environment env = Environment.of(Map.of(
        "app.host", "127.0.0.1",
        "app.port", "8080",
        "app.tags", "a,b,c",
        "app.meta.env", "test"
    ));
    assertEquals("127.0.0.1", env.string("app.host").unwrap());
    assertEquals(8080, env.integer("app.port").unwrap());
    assertEquals(java.util.List.of("a", "b", "c"), env.list("app.tags", io.iridium4j.core.result.Result::ok).unwrap());
    assertEquals(Map.of("env", "test"), env.map("app.meta", io.iridium4j.core.result.Result::ok).unwrap());
  }

  @Test
  void customizerAppliesClassAndMethodTestProperties() throws Exception {
    final ConfigContextCustomizer customizer = new ConfigContextCustomizer();
    final Method method = SampleTestHost.class.getDeclaredMethod("overriddenMethod");
    final ApplicationContext.Builder builder = ApplicationContext.builder().lifecycles(false);
    customizer.customize(SampleTestHost.class, method, builder);

    try (final ApplicationContext context = builder.start()) {
      final Environment env = context.get(Environment.class);
      assertEquals("class-only", env.string("test.classOnly").unwrap());
      assertEquals("method-wins", env.string("test.shared").unwrap());
      assertEquals("method-only", env.string("test.methodOnly").unwrap());
    }
  }

  @Test
  void generatedConfigBindingsResolveFromScopedPoolEnvironment() throws IOException {
    final SourceFile configSource = SourceFile.of("sample.AppSettings", """
        package sample;

        import io.iridium4j.config.ConfigurationProperties;
        import io.iridium4j.config.Default;

        @ConfigurationProperties("sample")
        public final class AppSettings {
          private final String label;

          public AppSettings(@Default("default-label") final String label) {
            this.label = label;
          }

          public String label() {
            return this.label;
          }
        }
        """);

    final SourceFile componentSource = SourceFile.of("sample.Greeter", """
        package sample;

        import io.iridium4j.config.Value;
        import io.iridium4j.core.component.Component;

        @Component
        public final class Greeter {
          private final String prefix;

          public Greeter(@Value("${sample.prefix:hi}") final String prefix) {
            this.prefix = prefix;
          }

          public String prefix() {
            return this.prefix;
          }
        }
        """);

    try (final CompilationResult result = CompilationTester.compile(new BeanProcessor(), configSource, componentSource)) {
      result.assertSucceeded();
      final Path generatedFile = this.findSingleGeneratedJava(result.sourcesDir(), "BeanRegistrarGenerated.java");
      final String relative = result.sourcesDir().relativize(generatedFile).toString().replace('\\', '/');
      final String generated = result.readGeneratedFile(relative);
      assertTrue(generated.contains("Environment.resolve(pool)"), () -> "Unexpected registrar:\n" + generated);
    }
  }

  private Path findSingleGeneratedJava(final Path sourcesDir, final String fileName) throws IOException {
    try (final Stream<Path> paths = Files.walk(sourcesDir)) {
      final List<Path> matches = paths
        .filter(path -> Files.isRegularFile(path) && path.getFileName().toString().equals(fileName))
        .toList();
      assertEquals(1, matches.size(), () -> "Expected one " + fileName + " but found " + matches);
      return matches.getFirst();
    }
  }

  @TestProperty(key = "test.classOnly", value = "class-only")
  @TestProperty(key = "test.shared", value = "from-class")
  private static final class SampleTestHost {

    @TestProperty(key = "test.shared", value = "method-wins")
    @TestProperty(key = "test.methodOnly", value = "method-only")
    void overriddenMethod() {
    }
  }
}
