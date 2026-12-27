package io.iridium4j.data.migration;

import io.iridium4j.core.result.Result;
import io.iridium4j.data.migration.backend.AdaptedMigration;
import io.iridium4j.data.migration.backend.AppliedMigration;
import io.iridium4j.data.migration.backend.MigrationBackend;
import io.iridium4j.data.migration.format.MigrationFormatAdapter;
import io.iridium4j.data.migration.result.MigrationFailure;
import io.iridium4j.data.migration.result.MigrationResult;
import io.iridium4j.data.migration.result.MigrationStatus;
import io.iridium4j.data.migration.source.MigrationSource;
import lombok.NonNull;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Framework-agnostic migration runner that coordinates loading Iridium-format
 * {@link Migration}s, adapting them through a backend's {@link MigrationFormatAdapter},
 * and executing them on a pluggable {@link MigrationBackend}.
 *
 * <p>Application code interacts exclusively with {@code MigrationRunner} and
 * Iridium's own migration format, allowing the underlying engine (such as Flyway
 * or Liquibase) to be swapped without modifying migrations or call sites.
 */
public final class MigrationRunner {

  private static final Comparator<AppliedMigration> HISTORY_ORDER = Comparator
    .comparingInt(AppliedMigration::executionOrder)
    .thenComparing(AppliedMigration::version);

  private final MigrationBackend<?> backend;
  private final MigrationSource source;

  private MigrationRunner(
    final @NonNull MigrationBackend<?> backend,
    final @NonNull MigrationSource source
  ) {
    this.backend = backend;
    this.source = source;
  }

  /**
   * Creates a runner backed by the given pluggable backend and migration source.
   *
   * @param backend the pluggable migration backend
   * @param source  the source supplying Iridium-format migrations
   * @return a new migration runner instance
   */
  public static MigrationRunner of(
    final @NonNull MigrationBackend<?> backend,
    final @NonNull MigrationSource source
  ) {
    return new MigrationRunner(backend, source);
  }

  /**
   * Creates a runner using the single {@link MigrationBackend} discovered on
   * the classpath via {@link MigrationBackend#load()}.
   *
   * @param source the source supplying Iridium-format migrations
   * @return a new migration runner instance
   * @throws IllegalStateException if no backend implementation is on the classpath
   */
  public static MigrationRunner create(final @NonNull MigrationSource source) {
    return new MigrationRunner(MigrationBackend.load(), source);
  }

  /**
   * Returns the pluggable backend used by this runner.
   *
   * @return the migration backend
   */
  public MigrationBackend<?> backend() {
    return this.backend;
  }

  /**
   * Returns the migration source used by this runner.
   *
   * @return the migration source
   */
  public MigrationSource source() {
    return this.source;
  }

  /**
   * Applies all pending migrations in chronological version order.
   *
   * @return the run outcome, or an error if loading, validation, adaptation, or execution fails
   */
  public Result<MigrationResult, Exception> migrate() {
    return Result.of(() -> this.migratePending(null));
  }

  /**
   * Applies all pending migrations up to and including the given target version.
   *
   * @param target the inclusive upper-bound version to migrate to
   * @return the run outcome, or an error if loading, validation, adaptation, or execution fails
   */
  public Result<MigrationResult, Exception> migrateTo(final @NonNull MigrationVersion target) {
    return Result.of(() -> this.migratePending(target));
  }

  /**
   * Reverts the single most recently applied migration.
   *
   * @return the run outcome, or an error if the migration is unknown, irreversible,
   *     or reverting fails
   */
  public Result<MigrationResult, Exception> revert() {
    return this.revert(1);
  }

  /**
   * Reverts up to {@code steps} most recently applied migrations in reverse
   * execution order.
   *
   * @param steps the positive number of applied migrations to revert
   * @return the run outcome, or an error if any target migration is unknown,
   *     irreversible, or reverting fails
   */
  public Result<MigrationResult, Exception> revert(final int steps) {
    if (steps <= 0) {
      throw new IllegalArgumentException("steps must be positive");
    }

    return Result.of(() -> this.revertSelected(orderedHistory -> orderedHistory.reversed().stream()
      .limit(steps)
      .toList()));
  }

  /**
   * Reverts all applied migrations strictly newer than the given target version,
   * in reverse execution order.
   *
   * @param target the version to revert back to (exclusive)
   * @return the run outcome, or an error if any target migration is unknown,
   *     irreversible, or reverting fails
   */
  public Result<MigrationResult, Exception> revertTo(final @NonNull MigrationVersion target) {
    return Result.of(() -> this.revertSelected(orderedHistory -> orderedHistory.reversed().stream()
      .filter(entry -> entry.version().isAfter(target))
      .toList()));
  }

  /**
   * Computes the current migration status by comparing migrations from the
   * configured source against those applied by the backend.
   *
   * @return the migration status snapshot, or an error if loading, validation, or querying fails
   */
  public Result<MigrationStatus, Exception> status() {
    return Result.of(() -> {
      final List<Migration> all = this.loadOrdered();
      final List<AppliedMigration> history = this.unwrap(this.backend.appliedMigrations());
      final List<AppliedMigration> orderedHistory = this.validateAndOrderHistory(all, history);

      final Set<MigrationVersion> appliedSet = new HashSet<>(orderedHistory.size());
      for (final AppliedMigration entry : orderedHistory) {
        appliedSet.add(entry.version());
      }

      final List<Migration> applied = new ArrayList<>();
      final List<Migration> pending = new ArrayList<>();
      for (final Migration migration : all) {
        if (appliedSet.contains(migration.version())) {
          applied.add(migration);
        } else {
          pending.add(migration);
        }
      }

      final Optional<MigrationVersion> current = orderedHistory.isEmpty()
        ? Optional.empty()
        : Optional.of(orderedHistory.getLast().version());

      return new MigrationStatus(applied, pending, current);
    });
  }

  private MigrationResult migratePending(final MigrationVersion target) throws Exception {
    final List<Migration> all = this.loadOrdered();
    final List<AppliedMigration> history = this.unwrap(this.backend.appliedMigrations());
    final List<AppliedMigration> orderedHistory = this.validateAndOrderHistory(all, history);

    final Set<MigrationVersion> applied = new HashSet<>(orderedHistory.size());
    for (final AppliedMigration entry : orderedHistory) {
      applied.add(entry.version());
    }

    final List<Migration> pending = all.stream()
      .filter(migration -> !applied.contains(migration.version()))
      .filter(migration -> target == null || !migration.version().isAfter(target))
      .toList();

    return pending.isEmpty() ? MigrationResult.empty() : this.applyWith(this.backend, pending);
  }

  private MigrationResult revertSelected(final HistorySelector selector) throws Exception {
    final List<Migration> all = this.loadOrdered();
    final List<AppliedMigration> history = this.unwrap(this.backend.appliedMigrations());
    final List<AppliedMigration> orderedHistory = this.validateAndOrderHistory(all, history);

    final List<AppliedMigration> targets = selector.select(orderedHistory);
    if (targets.isEmpty()) {
      return MigrationResult.empty();
    }

    final Map<MigrationVersion, Migration> byVersion = new HashMap<>(all.size());
    for (final Migration migration : all) {
      byVersion.put(migration.version(), migration);
    }

    final List<Migration> toRevert = new ArrayList<>(targets.size());
    for (final AppliedMigration target : targets) {
      final Migration migration = byVersion.get(target.version());
      if (migration == null) {
        throw this.error("Cannot revert unknown migration version: ", target.version());
      }
      if (!migration.reversible()) {
        throw this.error("Migration ", target.version(), " does not define a rollback script");
      }
      toRevert.add(migration);
    }

    return this.revertWith(this.backend, toRevert);
  }

  private List<Migration> loadOrdered() throws Exception {
    final List<Migration> ordered = this.unwrap(this.source.load()).stream()
      .sorted(Migration.byVersion())
      .toList();

    final Set<MigrationVersion> seen = new HashSet<>(ordered.size());
    for (final Migration migration : ordered) {
      if (!seen.add(migration.version())) {
        throw this.error("Duplicate migration version: ", migration.version());
      }
    }

    return ordered;
  }

  private List<AppliedMigration> validateAndOrderHistory(
    final List<Migration> sourceMigrations,
    final List<AppliedMigration> history
  ) {
    final Map<MigrationVersion, Migration> sourceByVersion = new HashMap<>(sourceMigrations.size());
    for (final Migration migration : sourceMigrations) {
      sourceByVersion.put(migration.version(), migration);
    }

    final List<AppliedMigration> orderedHistory = history.stream()
      .sorted(HISTORY_ORDER)
      .toList();

    final Set<MigrationVersion> seen = new HashSet<>(orderedHistory.size());
    for (final AppliedMigration applied : orderedHistory) {
      if (!seen.add(applied.version())) {
        throw this.error("Duplicate applied migration version: ", applied.version());
      }

      final Migration sourceMigration = sourceByVersion.get(applied.version());
      if (sourceMigration == null) {
        throw this.error(
          "Applied migration version ",
          applied.version(),
          " is missing from migration source"
        );
      }

      if (!sourceMigration.checksum().equals(applied.checksum())) {
        throw this.error(
          "Checksum mismatch for applied migration ",
          applied.version(),
          ": expected ",
          applied.checksum(),
          " but source has ",
          sourceMigration.checksum()
        );
      }
    }

    return orderedHistory;
  }

  private <T> MigrationResult applyWith(
    final MigrationBackend<T> target,
    final List<Migration> migrations
  ) throws Exception {
    final List<AdaptedMigration<T>> adapted = this.adaptAll(target.adapter(), migrations);
    final MigrationResult outcome = this.unwrap(target.apply(adapted));
    return this.requireSucceeded("apply", outcome);
  }

  private <T> MigrationResult revertWith(
    final MigrationBackend<T> target,
    final List<Migration> migrations
  ) throws Exception {
    final List<AdaptedMigration<T>> adapted = this.adaptAll(target.adapter(), migrations);
    final MigrationResult outcome = this.unwrap(target.revert(adapted));
    return this.requireSucceeded("revert", outcome);
  }

  private MigrationResult requireSucceeded(
    final String operation,
    final MigrationResult outcome
  ) {
    if (outcome.failed()) {
      final MigrationFailure first = outcome.failedMigrations().getFirst();
      final String message = String.format(
        "Migration %s failed at version %s (%s): %s",
        operation,
        first.migration().version(),
        first.migration().description(),
        first.cause().getMessage()
      );
      throw new MigrationException(message, first.cause(), outcome);
    }

    return outcome;
  }

  private <T> List<AdaptedMigration<T>> adaptAll(
    final @NonNull MigrationFormatAdapter<T> adapter,
    final List<Migration> migrations
  ) throws Exception {
    final List<T> adapted = this.unwrap(adapter.adaptAll(migrations));
    if (adapted.size() != migrations.size()) {
      throw this.error(
        "MigrationFormatAdapter returned ",
        adapted.size(),
        " migrations for ",
        migrations.size(),
        " inputs"
      );
    }

    final List<AdaptedMigration<T>> paired = new ArrayList<>(migrations.size());
    for (int i = 0; i < migrations.size(); i++) {
      paired.add(new AdaptedMigration<>(migrations.get(i), adapted.get(i)));
    }

    return List.copyOf(paired);
  }

  private <T> T unwrap(final Result<T, Exception> result) throws Exception {
    if (result.isErr()) {
      throw result.unwrapErr();
    }

    return result.unwrap();
  }

  private MigrationException error(final Object... parts) {
    final StringBuilder message = new StringBuilder();
    for (final Object part : parts) {
      message.append(part);
    }

    return new MigrationException(message.toString());
  }

  /**
   * Selects applied migration records to revert.
   */
  @FunctionalInterface
  private interface HistorySelector {

    /**
     * Selects the ordered subset of applied migration records to revert.
     *
     * @param orderedHistory the applied migrations ordered by ascending execution order
     * @return the ordered list of applied migrations to revert
     */
    List<AppliedMigration> select(final List<AppliedMigration> orderedHistory);
  }
}
