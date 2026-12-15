package cc.asylum.iridium.data.migration.backend;

import java.util.ServiceLoader;

/**
 * Lazily resolves the single {@link MigrationBackend} implementation available
 * through {@link ServiceLoader}. Internal to the migration runtime.
 */
final class MigrationBackendLoader {

  @SuppressWarnings("rawtypes")
  static final MigrationBackend<?> BACKEND = ServiceLoader.load(MigrationBackend.class)
      .findFirst()
      .orElseThrow(() -> new IllegalStateException("No MigrationBackend implementation on classpath"));

  private MigrationBackendLoader() {
  }
}
