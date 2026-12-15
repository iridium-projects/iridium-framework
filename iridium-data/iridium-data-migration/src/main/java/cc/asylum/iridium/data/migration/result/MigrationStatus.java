package cc.asylum.iridium.data.migration.result;

import cc.asylum.iridium.data.migration.Migration;
import cc.asylum.iridium.data.migration.MigrationVersion;
import lombok.NonNull;

import java.util.List;
import java.util.Optional;

/**
 * Snapshot of the current migration state reported by a {@link cc.asylum.iridium.data.migration.MigrationRunner}.
 *
 * @param applied        the known migrations that have already been applied, ordered by version
 * @param pending        the known migrations that have not yet been applied, ordered by version
 * @param currentVersion the highest applied migration version, or empty when none are applied
 */
public record MigrationStatus(
    @NonNull List<Migration> applied,
    @NonNull List<Migration> pending,
    @NonNull Optional<MigrationVersion> currentVersion) {

  /**
   * Defensively copies the migration lists.
   *
   * @param applied        the applied migrations
   * @param pending        the pending migrations
   * @param currentVersion the current schema version
   */
  public MigrationStatus {
    applied = List.copyOf(applied);
    pending = List.copyOf(pending);
  }

  /**
   * Returns whether there are no pending migrations to apply.
   *
   * @return {@code true} when {@link #pending()} is empty
   */
  public boolean upToDate() {
    return pending.isEmpty();
  }
}
