package cc.asylum.iridium.data.migration.result;

import cc.asylum.iridium.data.migration.Migration;
import lombok.NonNull;

import java.time.Duration;
import java.util.List;

/**
 * Outcome of a migration run performed by a {@link cc.asylum.iridium.data.migration.backend.MigrationBackend}.
 *
 * @param completedMigrations the migrations applied or reverted successfully,
 *                            in execution order
 * @param failedMigrations    the migrations that failed, with their causes
 * @param duration            the elapsed time of the run
 */
public record MigrationResult(
    @NonNull List<Migration> completedMigrations,
    @NonNull List<MigrationFailure> failedMigrations,
    @NonNull Duration duration) {

  private static final MigrationResult EMPTY =
      new MigrationResult(List.of(), List.of(), Duration.ZERO);

  /**
   * Defensively copies the migration lists and validates {@code duration}.
   *
   * @param completedMigrations the completed migrations
   * @param failedMigrations    the failed migrations
   * @param duration            the non-negative elapsed duration
   */
  public MigrationResult {
    completedMigrations = List.copyOf(completedMigrations);
    failedMigrations = List.copyOf(failedMigrations);
    if (duration.isNegative()) {
      throw new IllegalArgumentException("duration must not be negative");
    }
  }

  /**
   * Returns an empty, successful result representing a no-op run.
   *
   * @return an empty result with zero duration
   */
  public static MigrationResult empty() {
    return EMPTY;
  }

  /**
   * Returns whether the run had any failures.
   *
   * @return {@code true} when at least one migration failed
   */
  public boolean failed() {
    return !failedMigrations.isEmpty();
  }

  /**
   * Returns whether the run completed without any failures.
   *
   * @return {@code true} when no migration failed
   */
  public boolean succeeded() {
    return failedMigrations.isEmpty();
  }
}
