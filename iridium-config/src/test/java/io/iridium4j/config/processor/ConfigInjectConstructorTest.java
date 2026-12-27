package io.iridium4j.config.processor;

import io.iridium4j.codegen.test.CompilationResult;
import io.iridium4j.codegen.test.CompilationTester;
import io.iridium4j.codegen.test.SourceFile;
import io.iridium4j.core.processor.bean.BeanProcessor;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ConfigInjectConstructorTest {

  @Test
  void compilesMultiConstructorConfigurationPropertiesWithSingleInjectConstructor() throws IOException {
    final SourceFile source = SourceFile.of("sample.WsConfig", """
      package sample;

      import io.iridium4j.config.ConfigurationProperties;
      import io.iridium4j.config.Default;
      import io.iridium4j.core.component.Inject;

      @ConfigurationProperties("iridium.ws")
      public final class WsConfig {
        private final String host;
        private final int port;
        private final int maxConnections;

        public WsConfig(
          @Default("0.0.0.0") final String host,
          @Default("8081") final int port
        ) {
          this(host, port, 1024);
        }

        @Inject
        public WsConfig(
          @Default("0.0.0.0") final String host,
          @Default("8081") final int port,
          @Default("1024") final int maxConnections
        ) {
          this.host = host;
          this.port = port;
          this.maxConnections = maxConnections;
        }

        public String host() {
          return this.host;
        }

        public int port() {
          return this.port;
        }

        public int maxConnections() {
          return this.maxConnections;
        }
      }
      """);

    try (final CompilationResult result = CompilationTester.compile(new BeanProcessor(), source)) {
      result.assertSucceeded();
      final Path generatedFile = this.findSingleGeneratedJava(result.sourcesDir(), "BeanRegistrarGenerated.java");
      final String relative = result.sourcesDir().relativize(generatedFile).toString().replace('\\', '/');
      final String generated = result.readGeneratedFile(relative);
      assertTrue(generated.contains("iridium.ws.maxConnections"), () -> "Unexpected registrar:\n" + generated);
    }
  }

  @Test
  void rejectsMultiConstructorConfigurationPropertiesWithoutUniqueNonPrivateInjectConstructor() {
    final SourceFile noInject = SourceFile.of("sample.NoInjectConfig", """
      package sample;

      import io.iridium4j.config.ConfigurationProperties;

      @ConfigurationProperties("sample")
      public final class NoInjectConfig {
        public NoInjectConfig(final String host) {
        }

        public NoInjectConfig(final String host, final int port) {
        }
      }
      """);

    try (final CompilationResult result = CompilationTester.compile(new BeanProcessor(), noInject)) {
      result.assertFailed();
      result.assertErrorContaining("@Inject");
    }

    final SourceFile multipleInject = SourceFile.of("sample.MultipleInjectConfig", """
      package sample;

      import io.iridium4j.config.ConfigurationProperties;
      import io.iridium4j.core.component.Inject;

      @ConfigurationProperties("sample")
      public final class MultipleInjectConfig {
        @Inject
        public MultipleInjectConfig(final String host) {
        }

        @Inject
        public MultipleInjectConfig(final String host, final int port) {
        }
      }
      """);

    try (final CompilationResult result = CompilationTester.compile(new BeanProcessor(), multipleInject)) {
      result.assertFailed();
      result.assertErrorContaining("@Inject");
    }

    final SourceFile privateInject = SourceFile.of("sample.PrivateInjectConfig", """
      package sample;

      import io.iridium4j.config.ConfigurationProperties;
      import io.iridium4j.core.component.Inject;

      @ConfigurationProperties("sample")
      public final class PrivateInjectConfig {
        public PrivateInjectConfig(final String host) {
        }

        @Inject
        private PrivateInjectConfig(final String host, final int port) {
        }
      }
      """);

    try (final CompilationResult result = CompilationTester.compile(new BeanProcessor(), privateInject)) {
      result.assertFailed();
      result.assertErrorContaining("@Inject");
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
}
