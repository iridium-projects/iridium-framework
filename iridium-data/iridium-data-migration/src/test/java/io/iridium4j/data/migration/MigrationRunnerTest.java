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
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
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
    backend.applied.add(new AppliedMigration(MigrationVersion.of(2026, 12, 1, 1), "deadbeef", 1));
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
      public Result<List<AppliedMigration>, Exception> appliedMigrations() {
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
      public Result<List<AppliedMigration>, Exception> appliedMigrations() {
        return Result.ok(List.of(new AppliedMigration(M1.version(), M1.checksum(), 1)));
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

  @Test
  void migrateAndRevertReturnErrCarryingPartialResultWhenBackendReportsFailedScript() {
    final Migration m3Reversible = Migration.of(
      MigrationVersion.of(2026, 12, 14, 1),
      "add index",
      "CREATE INDEX idx_users_email ON users (email);",
      "DROP INDEX idx_users_email;"
    );
    final IllegalStateException applyCause = new IllegalStateException("syntax error in M2");
    final IllegalStateException revertCause = new IllegalStateException("rollback failed in M2");

    final List<AppliedMigration> history = new ArrayList<>();
    final MigrationBackend<String> partialFailureBackend = new MigrationBackend<>() {
      @Override
      public String name() {
        return "partial-failure";
      }

      @Override
      public MigrationFormatAdapter<String> adapter() {
        return migration -> Result.ok(migration.up());
      }

      @Override
      public Result<List<AppliedMigration>, Exception> appliedMigrations() {
        return Result.ok(List.copyOf(history));
      }

      @Override
      public Result<MigrationResult, Exception> apply(final List<AdaptedMigration<String>> migrations) {
        return Result.ok(new MigrationResult(
          List.of(M1),
          List.of(new MigrationFailure(M2, applyCause)),
          Duration.ofMillis(5)
        ));
      }

      @Override
      public Result<MigrationResult, Exception> revert(final List<AdaptedMigration<String>> migrations) {
        return Result.ok(new MigrationResult(
          List.of(m3Reversible),
          List.of(new MigrationFailure(M2, revertCause)),
          Duration.ofMillis(3)
        ));
      }
    };

    final MigrationRunner runner = MigrationRunner.of(
      partialFailureBackend,
      MigrationSource.of(M1, M2, m3Reversible)
    );

    final Result<MigrationResult, Exception> migrateResult = runner.migrate();
    assertTrue(migrateResult.isErr());
    final MigrationException migrateErr = assertInstanceOf(MigrationException.class, migrateResult.unwrapErr());
    assertEquals(applyCause, migrateErr.getCause());
    assertTrue(migrateErr.getMessage().contains(M2.version().value()));
    final MigrationResult migratePartial = migrateErr.partialResult().orElseThrow();
    assertEquals(List.of(M1), migratePartial.completedMigrations());
    assertEquals(1, migratePartial.failedMigrations().size());
    assertEquals(M2, migratePartial.failedMigrations().getFirst().migration());
    assertEquals(applyCause, migratePartial.failedMigrations().getFirst().cause());
    assertEquals(Duration.ofMillis(5), migratePartial.duration());

    history.add(new AppliedMigration(M1.version(), M1.checksum(), 1));
    history.add(new AppliedMigration(M2.version(), M2.checksum(), 2));
    history.add(new AppliedMigration(m3Reversible.version(), m3Reversible.checksum(), 3));

    final Result<MigrationResult, Exception> revertResult = runner.revert(2);
    assertTrue(revertResult.isErr());
    final MigrationException revertErr = assertInstanceOf(MigrationException.class, revertResult.unwrapErr());
    assertEquals(revertCause, revertErr.getCause());
    assertTrue(revertErr.getMessage().contains(M2.version().value()));
    final MigrationResult revertPartial = revertErr.partialResult().orElseThrow();
    assertEquals(List.of(m3Reversible), revertPartial.completedMigrations());
    assertEquals(1, revertPartial.failedMigrations().size());
    assertEquals(M2, revertPartial.failedMigrations().getFirst().migration());
    assertEquals(revertCause, revertPartial.failedMigrations().getFirst().cause());
    assertEquals(Duration.ofMillis(3), revertPartial.duration());

    assertTrue(new MigrationException("plain error").partialResult().isEmpty());
  }

  @Test
  void detectsModifiedAppliedMigrationScriptViaChecksumOnMigrateStatusAndRevert() {
    final InMemoryBackend backend = new InMemoryBackend();
    MigrationRunner.of(backend, MigrationSource.of(M1, M2)).migrate().unwrap();

    final Migration modifiedM1 = Migration.of(
      M1.version(),
      M1.description(),
      "CREATE TABLE users (id BIGINT PRIMARY KEY, edited BOOLEAN);",
      M1.down().orElse(null)
    );
    final MigrationRunner tamperedRunner = MigrationRunner.of(backend, MigrationSource.of(modifiedM1, M2));

    final Result<MigrationResult, Exception> migrateResult = tamperedRunner.migrate();
    assertTrue(migrateResult.isErr());
    final MigrationException migrateErr = assertInstanceOf(MigrationException.class, migrateResult.unwrapErr());
    assertTrue(migrateErr.getMessage().contains("Checksum mismatch"));
    assertTrue(migrateErr.getMessage().contains(M1.version().value()));

    final Result<MigrationStatus, Exception> statusResult = tamperedRunner.status();
    assertTrue(statusResult.isErr());
    final MigrationException statusErr = assertInstanceOf(MigrationException.class, statusResult.unwrapErr());
    assertTrue(statusErr.getMessage().contains("Checksum mismatch"));

    final Result<MigrationResult, Exception> revertResult = tamperedRunner.revert();
    assertTrue(revertResult.isErr());
    final MigrationException revertErr = assertInstanceOf(MigrationException.class, revertResult.unwrapErr());
    assertTrue(revertErr.getMessage().contains("Checksum mismatch"));
    assertTrue(backend.executedDown.isEmpty());
  }

  @Test
  void detectsDeletedAppliedMigrationScriptOnMigrateAndStatus() {
    final InMemoryBackend backend = new InMemoryBackend();
    MigrationRunner.of(backend, MigrationSource.of(M1, M2)).migrate().unwrap();

    final MigrationRunner missingScriptRunner = MigrationRunner.of(backend, MigrationSource.of(M2));

    final Result<MigrationResult, Exception> migrateResult = missingScriptRunner.migrate();
    assertTrue(migrateResult.isErr());
    final MigrationException migrateErr = assertInstanceOf(MigrationException.class, migrateResult.unwrapErr());
    assertTrue(migrateErr.getMessage().contains("missing from migration source"));
    assertTrue(migrateErr.getMessage().contains(M1.version().value()));

    final Result<MigrationStatus, Exception> statusResult = missingScriptRunner.status();
    assertTrue(statusResult.isErr());
    final MigrationException statusErr = assertInstanceOf(MigrationException.class, statusResult.unwrapErr());
    assertTrue(statusErr.getMessage().contains("missing from migration source"));
    assertTrue(statusErr.getMessage().contains(M1.version().value()));
  }

  @Test
  void revertUndoesLastAppliedMigrationByExecutionOrderRatherThanHighestVersion() {
    final Migration m3Reversible = Migration.of(
      MigrationVersion.of(2026, 12, 14, 1),
      "add index",
      "CREATE INDEX idx_users_email ON users (email);",
      "DROP INDEX idx_users_email;"
    );
    final InMemoryBackend backend = new InMemoryBackend();

    MigrationRunner.of(backend, MigrationSource.of(M1, m3Reversible)).migrate().unwrap();

    final MigrationRunner fullRunner = MigrationRunner.of(backend, MigrationSource.of(M1, M2, m3Reversible));
    final MigrationResult outOfOrderApply = fullRunner.migrate().unwrap();
    assertEquals(List.of(M2), outOfOrderApply.completedMigrations());
    assertEquals(Optional.of(M2.version()), fullRunner.status().unwrap().currentVersion());

    final MigrationResult singleRevert = fullRunner.revert(1).unwrap();
    assertEquals(List.of(M2), singleRevert.completedMigrations());
    assertEquals(Optional.of(m3Reversible.version()), fullRunner.status().unwrap().currentVersion());

    fullRunner.migrate().unwrap();
    final MigrationResult revertToM1 = fullRunner.revertTo(M1.version()).unwrap();
    assertEquals(List.of(M2, m3Reversible), revertToM1.completedMigrations());
    assertEquals(Optional.of(M1.version()), fullRunner.status().unwrap().currentVersion());
  }

  @Test
  void rejectsDuplicateAppliedVersionsAndValidatesAppliedMigrationInvariants() {
    final InMemoryBackend backend = new InMemoryBackend();
    backend.applied.add(new AppliedMigration(M1.version(), M1.checksum(), 1));
    backend.applied.add(new AppliedMigration(M1.version(), M1.checksum(), 2));

    final MigrationRunner runner = MigrationRunner.of(backend, MigrationSource.of(M1));
    assertTrue(runner.migrate().isErr());
    assertInstanceOf(MigrationException.class, runner.status().unwrapErr());
    assertEquals(List.of(M1.version(), M1.version()), backend.appliedVersions().unwrap());

    assertThrows(NullPointerException.class, () -> new AppliedMigration(null, "abc", 1));
    assertThrows(NullPointerException.class, () -> new AppliedMigration(M1.version(), null, 1));
    assertThrows(IllegalArgumentException.class, () -> new AppliedMigration(M1.version(), "   ", 1));
  }

  private record NativeScript(String upCommand, String downCommand) {
  }

  private static final class InMemoryBackend implements MigrationBackend<NativeScript> {

    private final List<AppliedMigration> applied = new ArrayList<>();
    private final List<String> executedUp = new ArrayList<>();
    private final List<String> executedDown = new ArrayList<>();
    private int executionCounter = 0;

    @Override
    public String name() {
      return "in-memory";
    }

    @Override
    public MigrationFormatAdapter<NativeScript> adapter() {
      return migration -> Result.ok(new NativeScript(
        "V" + migration.version() + "::" + migration.up(),
        migration.down().map(down -> "U" + migration.version() + "::" + down).orElse(null)
      ));
    }

    @Override
    public Result<List<AppliedMigration>, Exception> appliedMigrations() {
      return Result.ok(List.copyOf(this.applied));
    }

    @Override
    public Result<MigrationResult, Exception> apply(final List<AdaptedMigration<NativeScript>> migrations) {
      final List<Migration> completed = new ArrayList<>();
      for (final AdaptedMigration<NativeScript> entry : migrations) {
        this.executedUp.add(entry.adapted().upCommand());
        this.applied.add(new AppliedMigration(
          entry.version(),
          entry.migration().checksum(),
          ++this.executionCounter
        ));
        completed.add(entry.migration());
      }
      return Result.ok(new MigrationResult(completed, List.of(), Duration.ofMillis(1)));
    }

    @Override
    public Result<MigrationResult, Exception> revert(final List<AdaptedMigration<NativeScript>> migrations) {
      final List<Migration> completed = new ArrayList<>();
      for (final AdaptedMigration<NativeScript> entry : migrations) {
        this.executedDown.add(entry.adapted().downCommand());
        this.applied.removeIf(record -> record.version().equals(entry.version()));
        completed.add(entry.migration());
      }
      return Result.ok(new MigrationResult(completed, List.of(), Duration.ofMillis(1)));
    }
  }
}
