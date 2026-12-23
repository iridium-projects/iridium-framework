package cc.asylum.iridium.data.migration.backend;

import cc.asylum.iridium.core.util.ServiceUtils;

/**
 * Lazily resolves the single {@link MigrationBackend} implementation available
 * through {@link java.util.ServiceLoader}. Internal to the migration runtime.
 */
final class MigrationBackendLoader {

  @SuppressWarnings("rawtypes")
  static final MigrationBackend<?> BACKEND = ServiceUtils.loadRequired(MigrationBackend.class);

  private MigrationBackendLoader() {
  }
}
