package io.iridium4j.data.migration;

import io.iridium4j.core.result.Result;
import io.iridium4j.data.migration.backend.AdaptedMigration;
import io.iridium4j.data.migration.backend.MigrationBackend;
import io.iridium4j.data.migration.format.MigrationFormatAdapter;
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

  private final MigrationBackend<?> backend;
  private final MigrationSource source;

  private MigrationRunner(
      final @NonNull MigrationBackend<?> backend,
      final @NonNull MigrationSource source) {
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
      final @NonNull MigrationSource source) {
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
    return backend;
  }

  /**
   * Returns the migration source used by this runner.
   *
   * @return the migration source
   */
  public MigrationSource source() {
    return source;
  }

  /**
   * Applies all pending migrations in chronological version order.
   *
   * @return the run outcome, or an error if loading, adaptation, or execution fails
   */
  public Result<MigrationResult, Exception> migrate() {
    return Result.of(() -> migratePending(null));
  }

  /**
   * Applies all pending migrations up to and including the given target version.
   *
   * @param target the inclusive upper-bound version to migrate to
   * @return the run outcome, or an error if loading, adaptation, or execution fails
   */
  public Result<MigrationResult, Exception> migrateTo(final @NonNull MigrationVersion target) {
    return Result.of(() -> migratePending(target));
  }

  /**
   * Reverts the single most recently applied migration.
   *
   * @return the run outcome, or an error if the migration is unknown, irreversible,
   *     or reverting fails
   */
  public Result<MigrationResult, Exception> revert() {
    return revert(1);
  }

  /**
   * Reverts up to {@code steps} most recently applied migrations in reverse
   * chronological order.
   *
   * @param steps the positive number of applied migrations to revert
   * @return the run outcome, or an error if any target migration is unknown,
   *     irreversible, or reverting fails
   */
  public Result<MigrationResult, Exception> revert(final int steps) {
    if (steps <= 0) {
      throw new IllegalArgumentException("steps must be positive");
    }
    return Result.of(() -> revertSelected(applied -> applied.stream()
        .sorted(Comparator.reverseOrder())
        .limit(steps)
        .toList()));
  }

  /**
   * Reverts all applied migrations strictly newer than the given target version,
   * in reverse chronological order.
   *
   * @param target the version to revert back to (exclusive)
   * @return the run outcome, or an error if any target migration is unknown,
   *     irreversible, or reverting fails
   */
  public Result<MigrationResult, Exception> revertTo(final @NonNull MigrationVersion target) {
    return Result.of(() -> revertSelected(applied -> applied.stream()
        .filter(version -> version.isAfter(target))
        .sorted(Comparator.reverseOrder())
        .toList()));
  }

  /**
   * Computes the current migration status by comparing migrations from the
   * configured source against those applied by the backend.
   *
   * @return the migration status snapshot, or an error if loading or querying fails
   */
  public Result<MigrationStatus, Exception> status() {
    return Result.of(() -> {
      final List<Migration> all = loadOrdered();
      final List<MigrationVersion> appliedList = unwrap(backend.appliedVersions());
      final Set<MigrationVersion> appliedSet = new HashSet<>(appliedList);

      final List<Migration> applied = new ArrayList<>();
      final List<Migration> pending = new ArrayList<>();
      for (final Migration migration : all) {
        if (appliedSet.contains(migration.version())) {
          applied.add(migration);
        } else {
          pending.add(migration);
        }
      }

      final Optional<MigrationVersion> current = appliedList.stream().max(Comparator.naturalOrder());
      return new MigrationStatus(applied, pending, current);
    });
  }

  private MigrationResult migratePending(final MigrationVersion target) throws Exception {
    final List<Migration> all = loadOrdered();
    final Set<MigrationVersion> applied = new HashSet<>(unwrap(backend.appliedVersions()));
    final List<Migration> pending = all.stream()
        .filter(migration -> !applied.contains(migration.version()))
        .filter(migration -> target == null || !migration.version().isAfter(target))
        .toList();

    return pending.isEmpty() ? MigrationResult.empty() : applyWith(backend, pending);
  }

  private MigrationResult revertSelected(final VersionSelector selector) throws Exception {
    final List<Migration> all = loadOrdered();
    final List<MigrationVersion> targets = selector.select(unwrap(backend.appliedVersions()));
    if (targets.isEmpty()) {
      return MigrationResult.empty();
    }

    final Map<MigrationVersion, Migration> byVersion = new HashMap<>(all.size());
    for (final Migration migration : all) {
      byVersion.put(migration.version(), migration);
    }

    final List<Migration> toRevert = new ArrayList<>(targets.size());
    for (final MigrationVersion version : targets) {
      final Migration migration = byVersion.get(version);
      if (migration == null) {
        throw error("Cannot revert unknown migration version: ", version);
      }
      if (!migration.reversible()) {
        throw error("Migration ", version, " does not define a rollback script");
      }
      toRevert.add(migration);
    }

    return revertWith(backend, toRevert);
  }

  private List<Migration> loadOrdered() throws Exception {
    final List<Migration> ordered = unwrap(source.load()).stream()
        .sorted(Migration.byVersion())
        .toList();

    final Set<MigrationVersion> seen = new HashSet<>(ordered.size());
    for (final Migration migration : ordered) {
      if (!seen.add(migration.version())) {
        throw error("Duplicate migration version: ", migration.version());
      }
    }
    return ordered;
  }

  private static <T> MigrationResult applyWith(
      final MigrationBackend<T> target,
      final List<Migration> migrations) throws Exception {
    return unwrap(target.apply(adaptAll(target.adapter(), migrations)));
  }

  private static <T> MigrationResult revertWith(
      final MigrationBackend<T> target,
      final List<Migration> migrations) throws Exception {
    return unwrap(target.revert(adaptAll(target.adapter(), migrations)));
  }

  private static <T> List<AdaptedMigration<T>> adaptAll(
      final @NonNull MigrationFormatAdapter<T> adapter,
      final List<Migration> migrations) throws Exception {
    final List<T> adapted = unwrap(adapter.adaptAll(migrations));
    if (adapted.size() != migrations.size()) {
      throw error(
          "MigrationFormatAdapter returned ", adapted.size(),
          " migrations for ", migrations.size(), " inputs");
    }

    final List<AdaptedMigration<T>> paired = new ArrayList<>(migrations.size());
    for (int i = 0; i < migrations.size(); i++) {
      paired.add(new AdaptedMigration<>(migrations.get(i), adapted.get(i)));
    }
    return List.copyOf(paired);
  }

  private static <T> T unwrap(final Result<T, Exception> result) throws Exception {
    if (result.isErr()) {
      throw result.unwrapErr();
    }
    return result.unwrap();
  }

  private static MigrationException error(final Object... parts) {
    final StringBuilder message = new StringBuilder();
    for (final Object part : parts) {
      message.append(part);
    }
    return new MigrationException(message.toString());
  }

  /**
   * Selects applied migration versions to revert.
   */
  @FunctionalInterface
  private interface VersionSelector {

    /**
     * Selects the ordered subset of applied migration versions to revert.
     *
     * @param applied the versions currently recorded as applied by the backend
     * @return the ordered list of versions to revert
     */
    List<MigrationVersion> select(List<MigrationVersion> applied);
  }
}
