package io.iridium4j.data.migration.backend;

import io.iridium4j.data.migration.MigrationVersion;
import lombok.NonNull;

/**
 * Record of a migration that has already been applied by a {@link MigrationBackend}.
 *
 * <p>Carries the applied {@link #version()}, the recorded integrity {@link #checksum()},
 * and the {@link #executionOrder()} assigned by the backend when the migration ran.
 *
 * @param version        the applied migration version
 * @param checksum       the checksum recorded when the migration was applied
 * @param executionOrder the execution order assigned by the backend
 */
public record AppliedMigration(
  @NonNull MigrationVersion version,
  @NonNull String checksum,
  int executionOrder
) {

  /**
   * Validates that {@code checksum} is not blank.
   *
   * @param version        the applied migration version
   * @param checksum       the recorded checksum
   * @param executionOrder the execution order
   */
  public AppliedMigration {
    if (checksum.isBlank()) {
      throw new IllegalArgumentException("checksum must not be blank");
    }
  }
}
