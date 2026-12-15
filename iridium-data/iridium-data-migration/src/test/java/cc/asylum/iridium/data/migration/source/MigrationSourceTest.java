package cc.asylum.iridium.data.migration.source;

import cc.asylum.iridium.core.result.Result;
import cc.asylum.iridium.data.migration.Migration;
import cc.asylum.iridium.data.migration.MigrationException;
import cc.asylum.iridium.data.migration.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class MigrationSourceTest {

  @Test
  void loadsFromClasspathInVersionOrderAndIgnoresOtherFiles() {
    final Result<List<Migration>, Exception> result =
        MigrationSource.classpath("migrations").load();

    assertTrue(result.isOk());
    final List<Migration> migrations = result.unwrap();
    assertEquals(2, migrations.size());
    assertEquals(MigrationVersion.of(2026, 12, 13, 1), migrations.get(0).version());
    assertEquals("create users", migrations.get(0).description());
    assertTrue(migrations.get(0).transactional());
    assertEquals(MigrationVersion.of(2026, 12, 13, 2), migrations.get(1).version());
    assertEquals("add email index concurrently", migrations.get(1).description());
    assertEquals(false, migrations.get(1).transactional());
  }

  @Test
  void loadsFromFilesystemDirectory(@TempDir final Path tempDir) throws IOException {
    Files.writeString(tempDir.resolve("2026_12_14_002__second.sql"), "-- @up\nCREATE TABLE b (id INT);");
    Files.writeString(tempDir.resolve("2026_12_14_001__first.sql"), "-- @up\nCREATE TABLE a (id INT);");
    Files.writeString(tempDir.resolve("notes.txt"), "ignored");
    Files.createDirectory(tempDir.resolve("nested"));

    final Result<List<Migration>, Exception> result = MigrationSource.directory(tempDir).load();

    assertTrue(result.isOk());
    final List<Migration> migrations = result.unwrap();
    assertEquals(2, migrations.size());
    assertEquals("first", migrations.get(0).description());
    assertEquals("second", migrations.get(1).description());
  }

  @Test
  void returnsErrorWhenDirectoryDoesNotExist(@TempDir final Path tempDir) {
    final Result<List<Migration>, Exception> result =
        MigrationSource.directory(tempDir.resolve("missing")).load();

    assertTrue(result.isErr());
    assertTrue(result.unwrapErr() instanceof MigrationException);
  }

  @Test
  void returnsErrorWhenDirectoryContainsInvalidMigration(@TempDir final Path tempDir) throws IOException {
    Files.writeString(tempDir.resolve("2026_12_14_001__broken.sql"), "-- @down\nDROP TABLE a;");

    final Result<List<Migration>, Exception> result = MigrationSource.directory(tempDir).load();

    assertTrue(result.isErr());
    assertTrue(result.unwrapErr() instanceof MigrationException);
  }

  @Test
  void loadsFromInMemoryList() {
    final Migration m1 = Migration.of(MigrationVersion.of(2026, 12, 13, 1), "first", "SELECT 1;");
    final Result<List<Migration>, Exception> result = MigrationSource.of(m1).load();

    assertTrue(result.isOk());
    assertEquals(List.of(m1), result.unwrap());
  }
}
