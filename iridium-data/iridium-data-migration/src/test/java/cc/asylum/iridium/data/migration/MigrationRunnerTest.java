package cc.asylum.iridium.data.migration;

import cc.asylum.iridium.core.result.Result;
import cc.asylum.iridium.data.migration.backend.AdaptedMigration;
import cc.asylum.iridium.data.migration.backend.MigrationBackend;
import cc.asylum.iridium.data.migration.format.MigrationFormatAdapter;
import cc.asylum.iridium.data.migration.result.MigrationFailure;
import cc.asylum.iridium.data.migration.result.MigrationResult;
import cc.asylum.iridium.data.migration.result.MigrationStatus;
import cc.asylum.iridium.data.migration.source.MigrationSource;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class MigrationRunnerTest {

  private static final Migration M1 = Migration.of(
      MigrationVersion.of(2026, 12, 13, 1),
      "create users",
      "CREATE TABLE users (id BIGINT PRIMARY KEY);",
      "DROP TABLE users;");

  private static final Migration M2 = Migration.of(
      MigrationVersion.of(2026, 12, 13, 2),
      "add email column",
      "ALTER TABLE users ADD COLUMN email VARCHAR(255);",
      "ALTER TABLE users DROP COLUMN email;");

  private static final Migration M3_IRREVERSIBLE = Migration.of(
      MigrationVersion.of(2026, 12, 14, 1),
      "backfill data",
      "UPDATE users SET email = 'unknown@example.com';");

  @Test
  void migratesPendingMigrationsInChronologicalOrderThroughFormatAdapter() {
    final InMemoryBackend backend = new InMemoryBackend();
    final MigrationRunner runner = MigrationRunner.of(backend, MigrationSource.of(M2, M1));

    final Result<MigrationResult, Exception> firstRun = runner.migrate();

    assertTrue(firstRun.isOk());
    assertTrue(firstRun.unwrap().succeeded());
    assertEquals(List.of(M1, M2), firstRun.unwrap().completedMigrations());
    assertEquals(
        List.of(
            "V2026_12_13_001::CREATE TABLE users (id BIGINT PRIMARY KEY);",
            "V2026_12_13_002::ALTER TABLE users ADD COLUMN email VARCHAR(255);"),
        backend.executedUp);

    final Result<MigrationResult, Exception> secondRun = runner.migrate();
    assertTrue(secondRun.isOk());
    assertTrue(secondRun.unwrap().completedMigrations().isEmpty());
  }

  @Test
  void migratesUpToTargetVersion() {
    final InMemoryBackend backend = new InMemoryBackend();
    final MigrationRunner runner = MigrationRunner.of(backend, MigrationSource.of(M1, M2, M3_IRREVERSIBLE));

    final MigrationResult result = runner.migrateTo(M2.version()).unwrap();

    assertEquals(List.of(M1, M2), result.completedMigrations());

    final MigrationStatus status = runner.status().unwrap();
    assertEquals(List.of(M1, M2), status.applied());
    assertEquals(List.of(M3_IRREVERSIBLE), status.pending());
    assertEquals(Optional.of(M2.version()), status.currentVersion());
    assertFalse(status.upToDate());
  }

  @Test
  void revertsMostRecentMigrationsInReverseChronologicalOrder() {
    final InMemoryBackend backend = new InMemoryBackend();
    final MigrationRunner runner = MigrationRunner.of(backend, MigrationSource.of(M1, M2));
    runner.migrate().unwrap();

    final MigrationResult singleRevert = runner.revert().unwrap();
    assertEquals(List.of(M2), singleRevert.completedMigrations());
    assertEquals(List.of("U2026_12_13_002::ALTER TABLE users DROP COLUMN email;"), backend.executedDown);

    final MigrationStatus afterOne = runner.status().unwrap();
    assertEquals(List.of(M1), afterOne.applied());
    assertEquals(List.of(M2), afterOne.pending());
    assertEquals(Optional.of(M1.version()), afterOne.currentVersion());
  }

  @Test
  void revertsToTargetVersion() {
    final InMemoryBackend backend = new InMemoryBackend();
    final MigrationRunner runner = MigrationRunner.of(backend, MigrationSource.of(M1, M2));
    runner.migrate().unwrap();

    final MigrationResult reverted = runner.revertTo(M1.version()).unwrap();
    assertEquals(List.of(M2), reverted.completedMigrations());
    assertEquals(Optional.of(M1.version()), runner.status().unwrap().currentVersion());
  }

  @Test
  void rejectsRevertingIrreversibleMigrationBeforeCallingBackend() {
    final InMemoryBackend backend = new InMemoryBackend();
    final MigrationRunner runner = MigrationRunner.of(backend, MigrationSource.of(M1, M3_IRREVERSIBLE));
    runner.migrate().unwrap();

    final Result<MigrationResult, Exception> revert = runner.revert();

    assertTrue(revert.isErr());
    assertTrue(revert.unwrapErr() instanceof MigrationException);
    assertTrue(backend.executedDown.isEmpty());
  }

  @Test
  void rejectsRevertingUnknownAppliedVersion() {
    final InMemoryBackend backend = new InMemoryBackend();
    backend.applied.add(MigrationVersion.of(2026, 12, 1, 1));
    final MigrationRunner runner = MigrationRunner.of(backend, MigrationSource.of(M1));

    final Result<MigrationResult, Exception> revert = runner.revert();

    assertTrue(revert.isErr());
    assertTrue(revert.unwrapErr() instanceof MigrationException);
  }

  @Test
  void rejectsDuplicateVersionsInSource() {
    final Migration duplicate = Migration.of(M1.version(), "duplicate", "SELECT 1;");
    final InMemoryBackend backend = new InMemoryBackend();
    final MigrationRunner runner = MigrationRunner.of(backend, MigrationSource.of(M1, duplicate));

    final Result<MigrationResult, Exception> result = runner.migrate();

    assertTrue(result.isErr());
    assertTrue(result.unwrapErr() instanceof MigrationException);
    assertTrue(backend.executedUp.isEmpty());
  }

  @Test
  void abortsWhenFormatAdaptationFails() {
    final MigrationBackend<String> failingAdapterBackend = new MigrationBackend<>() {
      @Override
      public String name() {
        return "failing-adapter";
      }

      @Override
      public MigrationFormatAdapter<String> adapter() {
        return migration -> Result.err(new MigrationException("Cannot adapt " + migration.version()));
      }

      @Override
      public Result<List<MigrationVersion>, Exception> appliedVersions() {
        return Result.ok(List.of());
      }

      @Override
      public Result<MigrationResult, Exception> apply(final List<AdaptedMigration<String>> migrations) {
        throw new AssertionError("apply should not be called when adaptation fails");
      }
    };

    final Result<MigrationResult, Exception> result =
        MigrationRunner.of(failingAdapterBackend, MigrationSource.of(M1)).migrate();

    assertTrue(result.isErr());
    assertTrue(result.unwrapErr().getMessage().contains(M1.version().value()));
  }

  @Test
  void defaultBackendRevertReturnsUnsupportedOperationError() {
    final MigrationBackend<String> forwardOnlyBackend = new MigrationBackend<>() {
      @Override
      public String name() {
        return "forward-only";
      }

      @Override
      public MigrationFormatAdapter<String> adapter() {
        return migration -> Result.ok(migration.up());
      }

      @Override
      public Result<List<MigrationVersion>, Exception> appliedVersions() {
        return Result.ok(List.of(M1.version()));
      }

      @Override
      public Result<MigrationResult, Exception> apply(final List<AdaptedMigration<String>> migrations) {
        return Result.ok(MigrationResult.empty());
      }
    };

    final Result<MigrationResult, Exception> result =
        MigrationRunner.of(forwardOnlyBackend, MigrationSource.of(M1)).revert();

    assertTrue(result.isErr());
    assertTrue(result.unwrapErr() instanceof UnsupportedOperationException);
  }

  @Test
  void resultCopiesListsDefensivelyAndValidatesInvariants() {
    final List<Migration> completed = new ArrayList<>(List.of(M1));
    final List<MigrationFailure> failed = new ArrayList<>(List.of(
        new MigrationFailure(M2, new IllegalStateException("boom"))));

    final MigrationResult result = new MigrationResult(completed, failed, Duration.ofMillis(10));

    completed.add(M3_IRREVERSIBLE);
    failed.add(new MigrationFailure(M3_IRREVERSIBLE, new IllegalStateException("boom")));

    assertEquals(1, result.completedMigrations().size());
    assertEquals(1, result.failedMigrations().size());
    assertTrue(result.failed());
    assertFalse(result.succeeded());
    assertThrows(NullPointerException.class, () -> new MigrationFailure(null, new IllegalStateException()));
    assertThrows(NullPointerException.class, () -> new MigrationFailure(M1, null));
    assertThrows(IllegalArgumentException.class, () -> new MigrationResult(List.of(), List.of(), Duration.ofMillis(-1)));
  }

  @Test
  void executesSameClasspathMigrationsAgainstDifferentBackends() {
    final MigrationSource classpathSource = MigrationSource.classpath("migrations");
    final InMemoryBackend firstBackend = new InMemoryBackend();
    final InMemoryBackend secondBackend = new InMemoryBackend();

    final MigrationResult firstResult = MigrationRunner.of(firstBackend, classpathSource).migrate().unwrap();
    final MigrationResult secondResult = MigrationRunner.of(secondBackend, classpathSource).migrate().unwrap();

    assertEquals(2, firstResult.completedMigrations().size());
    assertEquals(firstResult.completedMigrations(), secondResult.completedMigrations());
    assertTrue(MigrationRunner.of(firstBackend, classpathSource).status().unwrap().upToDate());
  }

  private record NativeScript(String upCommand, String downCommand) {
  }

  private static final class InMemoryBackend implements MigrationBackend<NativeScript> {

    private final List<MigrationVersion> applied = new ArrayList<>();
    private final List<String> executedUp = new ArrayList<>();
    private final List<String> executedDown = new ArrayList<>();

    @Override
    public String name() {
      return "in-memory";
    }

    @Override
    public MigrationFormatAdapter<NativeScript> adapter() {
      return migration -> Result.ok(new NativeScript(
          "V" + migration.version() + "::" + migration.up(),
          migration.down().map(down -> "U" + migration.version() + "::" + down).orElse(null)));
    }

    @Override
    public Result<List<MigrationVersion>, Exception> appliedVersions() {
      return Result.ok(List.copyOf(applied));
    }

    @Override
    public Result<MigrationResult, Exception> apply(final List<AdaptedMigration<NativeScript>> migrations) {
      final List<Migration> completed = new ArrayList<>();
      for (final AdaptedMigration<NativeScript> entry : migrations) {
        executedUp.add(entry.adapted().upCommand());
        applied.add(entry.version());
        completed.add(entry.migration());
      }
      return Result.ok(new MigrationResult(completed, List.of(), Duration.ofMillis(1)));
    }

    @Override
    public Result<MigrationResult, Exception> revert(final List<AdaptedMigration<NativeScript>> migrations) {
      final List<Migration> completed = new ArrayList<>();
      for (final AdaptedMigration<NativeScript> entry : migrations) {
        executedDown.add(entry.adapted().downCommand());
        applied.remove(entry.version());
        completed.add(entry.migration());
      }
      return Result.ok(new MigrationResult(completed, List.of(), Duration.ofMillis(1)));
    }
  }
}
