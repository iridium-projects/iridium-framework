package io.iridium4j.data.migration.backend;

import io.iridium4j.core.component.Component;
import io.iridium4j.core.result.Result;
import io.iridium4j.data.migration.Migration;
import io.iridium4j.data.migration.MigrationVersion;
import io.iridium4j.data.migration.format.MigrationFormatAdapter;
import io.iridium4j.data.migration.result.MigrationResult;

import java.util.List;

/**
 * Pluggable migration backend SPI that executes adapted migrations against a
 * concrete migration engine (such as Flyway or Liquibase).
 *
 * <p>A backend supplies a {@link MigrationFormatAdapter} to translate Iridium's
 * backend-agnostic {@link Migration} format into its native representation
 * {@code T}, tracks which {@link MigrationVersion}s have been applied, and
 * executes forward or backward runs on adapted migrations.
 *
 * <p>Implementations may be registered as {@link Component}s or discovered on
 * the classpath through {@link java.util.ServiceLoader} via {@link #load()}.
 *
 * @param <T> the backend-specific migration representation
 */
@Component
public interface MigrationBackend<T> {

  /**
   * Returns the human-readable identifier of this backend (for example,
   * {@code "flyway"} or {@code "liquibase"}).
   *
   * @return the backend name
   */
  String name();

  /**
   * Returns the format adapter that translates Iridium {@link Migration}s into
   * this backend's native representation.
   *
   * @return the format adapter
   */
  MigrationFormatAdapter<T> adapter();

  /**
   * Returns the history of migrations that have already been applied, including
   * recorded checksums and execution order.
   *
   * @return the applied migration records, or an error if the history cannot be read
   */
  Result<List<AppliedMigration>, Exception> appliedMigrations();

  /**
   * Returns the versions of migrations that have already been applied.
   *
   * @return the applied migration versions, or an error if the history cannot be read
   */
  default Result<List<MigrationVersion>, Exception> appliedVersions() {
    return this.appliedMigrations().map(entries -> entries.stream()
      .map(AppliedMigration::version)
      .toList());
  }

  /**
   * Applies the given adapted migrations in order, moving the schema forward.
   *
   * @param migrations the pending adapted migrations, ordered chronologically by version
   * @return the run outcome, or an error if the run could not start
   */
  Result<MigrationResult, Exception> apply(final List<AdaptedMigration<T>> migrations);

  /**
   * Reverts the given adapted migrations in order, moving the schema backward.
   *
   * <p>The default implementation returns an {@link UnsupportedOperationException}
   * error for backends that do not support rollbacks.
   *
   * @param migrations the applied adapted migrations to revert, ordered newest-first
   * @return the run outcome, or an error if reverting is unsupported or could not start
   */
  default Result<MigrationResult, Exception> revert(final List<AdaptedMigration<T>> migrations) {
    return Result.of(() -> {
      final String message = new StringBuilder("Migration backend '")
        .append(this.name())
        .append("' does not support reverting migrations")
        .toString();
      throw new UnsupportedOperationException(message);
    });
  }

  /**
   * Loads the first {@link MigrationBackend} implementation available on the
   * classpath via {@link java.util.ServiceLoader}.
   *
   * @return the discovered backend implementation
   * @throws IllegalStateException if no backend implementation is available
   */
  static MigrationBackend<?> load() {
    return MigrationBackendLoader.BACKEND;
  }
}
