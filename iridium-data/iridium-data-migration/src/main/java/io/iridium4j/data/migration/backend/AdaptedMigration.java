package io.iridium4j.data.migration.backend;

import io.iridium4j.data.migration.Migration;
import io.iridium4j.data.migration.MigrationVersion;
import lombok.NonNull;

/**
 * Pairs an Iridium {@link Migration} with its backend-specific adapted form.
 *
 * <p>Produced by adapting Iridium migrations through a
 * {@link io.iridium4j.data.migration.format.MigrationFormatAdapter} so that
 * a {@link MigrationBackend} can execute the native representation while
 * retaining full access to the original Iridium metadata for reporting.
 *
 * @param migration the original Iridium migration
 * @param adapted   the backend-specific representation produced by a
 *                  {@link io.iridium4j.data.migration.format.MigrationFormatAdapter}
 * @param <T>       the backend-specific migration type
 */
public record AdaptedMigration<T>(
    @NonNull Migration migration,
    @NonNull T adapted) {

  /**
   * Returns the version of the underlying Iridium migration.
   *
   * @return the migration version
   */
  public MigrationVersion version() {
    return migration.version();
  }
}
