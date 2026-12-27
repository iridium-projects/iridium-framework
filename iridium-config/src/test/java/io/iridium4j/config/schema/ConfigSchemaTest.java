package io.iridium4j.config.schema;

import io.iridium4j.config.ConfigurationProperties;
import io.iridium4j.config.Default;
import io.iridium4j.config.Value;
import io.iridium4j.config.source.Keys;
import io.iridium4j.config.source.Sources;
import io.iridium4j.core.bean.Bean;
import io.iridium4j.core.component.Inject;
import io.iridium4j.validation.annotation.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ConfigSchemaTest {

  enum Mode {
    DEV,
    PROD
  }

  record TlsConfig(String certPath, String keyPath) {
  }

  record Endpoint(String host, int port) {
  }

  @ConfigurationProperties("app")
  record AppConfig(
      String name,
      @Default("8080") int port,
      Mode mode,
      Optional<String> token,
      @Nullable TlsConfig tls,
      List<String> tags,
      List<Endpoint> endpoints,
      Map<String, Integer> limits
  ) {
  }

  static final class DemoService {
    DemoService(
        @Value("${service.greeting}") final String greeting,
        @Value("${service.retries:3}") final int retries
    ) {
    }

    @Bean
    String extra(@Value("${service.extra}") final String extra) {
      return extra;
    }
  }

  @ConfigurationProperties("ws")
  static final class MultiConstructorConfig {
    public MultiConstructorConfig(
      @Default("0.0.0.0") final String host,
      @Default("8081") final int port
    ) {
      this(host, port, 1024);
    }

    @Inject
    public MultiConstructorConfig(
      @Default("0.0.0.0") final String host,
      @Default("8081") final int port,
      @Default("1024") final int maxConnections
    ) {
    }
  }

  @ConfigurationProperties("ambiguous")
  static final class AmbiguousConstructorConfig {
    public AmbiguousConstructorConfig(final String host) {
    }

    public AmbiguousConstructorConfig(final String host, final int port) {
    }
  }

  @ConfigurationProperties("double-inject")
  static final class DoubleInjectConstructorConfig {
    @Inject
    public DoubleInjectConstructorConfig(final String host) {
    }

    @Inject
    public DoubleInjectConstructorConfig(final String host, final int port) {
    }
  }

  @ConfigurationProperties("private-inject")
  static final class PrivateInjectConstructorConfig {
    public PrivateInjectConstructorConfig(final String host) {
    }

    @Inject
    private PrivateInjectConstructorConfig(final String host, final int port) {
    }
  }

  @ConfigurationProperties("rec")
  record MultiConstructorRecord(String host, int port) {
    @Inject
    public MultiConstructorRecord(@Default("9090") final int port) {
      this("localhost", port);
    }
  }

  @Test
  void inspectsConfigurationPropertiesAndStandaloneValues() {
    final ConfigSchema schema = ConfigSchema.inspect(List.of(AppConfig.class, DemoService.class));

    final ConfigProperty name = find(schema, "app.name", null);
    assertTrue(name.required());
    assertEquals(ConfigValueType.STRING, name.valueType());
    assertEquals(ConfigSourceKind.CONFIGURATION_PROPERTIES, name.sourceKind());

    final ConfigProperty port = find(schema, "app.port", null);
    assertFalse(port.required());
    assertEquals("8080", port.defaultValue());
    assertEquals(ConfigValueType.INT, port.valueType());

    final ConfigProperty mode = find(schema, "app.mode", null);
    assertTrue(mode.required());
    assertEquals(ConfigValueType.ENUM, mode.valueType());
    assertEquals(List.of("DEV", "PROD"), mode.enumValues());

    final ConfigProperty token = find(schema, "app.token", null);
    assertFalse(token.required());
    assertTrue(token.optional());

    final ConfigProperty certPath = find(schema, "app.tls.certPath", null);
    assertTrue(certPath.required());
    assertEquals(List.of("app.tls"), certPath.conditionalPrefixes());

    final ConfigProperty tags = find(schema, "app.tags", null);
    assertEquals(ConfigValueType.LIST, tags.valueType());
    assertEquals(ConfigValueType.STRING, tags.itemType());

    final ConfigProperty endpointHost = find(schema, "host", "app.endpoints");
    assertTrue(endpointHost.required());

    final ConfigProperty limits = find(schema, "app.limits", null);
    assertEquals(ConfigValueType.MAP, limits.valueType());
    assertEquals(ConfigValueType.INT, limits.itemType());
    assertTrue(schema.mapPrefixes().contains("app.limits"));

    assertTrue(find(schema, "service.greeting", null).required());
    assertEquals("3", find(schema, "service.retries", null).defaultValue());
    assertTrue(find(schema, "service.extra", null).required());
  }

  @Test
  void exposesPublicKeysAndSourcesFileKeys(@TempDir final Path tempDir) throws IOException {
    Files.writeString(tempDir.resolve("application.yml"), "app:\n  name: demo\n", StandardCharsets.UTF_8);
    assertEquals("appname", Keys.canonical("app-name"));
    assertEquals(List.of("APP_NAME"), Keys.envCandidates("app.name"));

    try (URLClassLoader loader = new URLClassLoader(new URL[]{tempDir.toUri().toURL()}, ClassLoader.getPlatformClassLoader())) {
      final Sources sources = Sources.load(loader, new String[0], Map.of("ENV_ONLY", "1"), Map.of("sys.only", "2")).unwrap();
      assertTrue(sources.fileKeys().contains("app.name"));
      assertFalse(sources.fileKeys().contains("sys.only"));
    }
  }

  @Test
  void inspectsMultiConstructorConfigurationPropertiesWithInject() {
    final ConfigSchema valid = ConfigSchema.inspect(MultiConstructorConfig.class);
    assertEquals("0.0.0.0", find(valid, "ws.host", null).defaultValue());
    assertEquals("8081", find(valid, "ws.port", null).defaultValue());
    assertEquals("1024", find(valid, "ws.maxConnections", null).defaultValue());

    assertTrue(ConfigSchema.inspect(AmbiguousConstructorConfig.class).properties().isEmpty());
    assertTrue(ConfigSchema.inspect(DoubleInjectConstructorConfig.class).properties().isEmpty());
    assertTrue(ConfigSchema.inspect(PrivateInjectConstructorConfig.class).properties().isEmpty());

    final ConfigSchema rec = ConfigSchema.inspect(MultiConstructorRecord.class);
    assertEquals(1, rec.properties().size());
    final ConfigProperty recPort = find(rec, "rec.port", null);
    assertEquals(ConfigValueType.INT, recPort.valueType());
    assertEquals("9090", recPort.defaultValue());
  }

  private static ConfigProperty find(final ConfigSchema schema, final String key, final String indexedPrefix) {
    return schema.properties().stream()
        .filter(p -> key.equals(p.key())
            && ((indexedPrefix == null && p.indexedPrefix() == null)
                || (indexedPrefix != null && indexedPrefix.equals(p.indexedPrefix()))))
        .findFirst()
        .orElseThrow(() -> new AssertionError("Missing property: " + key));
  }
}
