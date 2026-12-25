package io.iridium4j.data.migration.backend;

import io.iridium4j.core.util.ServiceUtils;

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
