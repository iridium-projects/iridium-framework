package io.iridium4j.data.migration.source;

import io.iridium4j.core.result.Result;
import io.iridium4j.data.migration.Migration;
import io.iridium4j.data.migration.MigrationException;
import io.iridium4j.data.migration.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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

  @Test
  void loadsFromJarWithoutClosingCachedJarFile(@TempDir final Path tempDir) throws IOException {
    final Path jarPath = tempDir.resolve("migrations.jar");
    try (final JarOutputStream jarOut = new JarOutputStream(Files.newOutputStream(jarPath))) {
      jarOut.putNextEntry(new JarEntry("migrations/"));
      jarOut.closeEntry();
      jarOut.putNextEntry(new JarEntry("migrations/2026_12_14_001__init.sql"));
      jarOut.write("-- @up\nCREATE TABLE items (id INT);".getBytes(StandardCharsets.UTF_8));
      jarOut.closeEntry();
      jarOut.putNextEntry(new JarEntry("other/"));
      jarOut.closeEntry();
      jarOut.putNextEntry(new JarEntry("other/resource.txt"));
      jarOut.write("hello".getBytes(StandardCharsets.UTF_8));
      jarOut.closeEntry();
    }

    try (final URLClassLoader jarLoader = new URLClassLoader(new URL[] { jarPath.toUri().toURL() }, null)) {
      try (final InputStream before = jarLoader.getResourceAsStream("other/resource.txt")) {
        assertNotNull(before);
        assertEquals("hello", new String(before.readAllBytes(), StandardCharsets.UTF_8));
      }

      final Result<List<Migration>, Exception> result =
        MigrationSource.classpath("migrations", jarLoader).load();

      assertTrue(result.isOk());
      final List<Migration> migrations = result.unwrap();
      assertEquals(1, migrations.size());
      assertEquals(MigrationVersion.of(2026, 12, 14, 1), migrations.getFirst().version());
      assertEquals("init", migrations.getFirst().description());

      try (final InputStream after = jarLoader.getResourceAsStream("other/resource.txt")) {
        assertNotNull(after);
        assertEquals("hello", new String(after.readAllBytes(), StandardCharsets.UTF_8));
      }
    }
  }

  @Test
  void returnsErrorWhenClasspathLocationDoesNotExist() {
    final Result<List<Migration>, Exception> result =
      MigrationSource.classpath("nonexistent/migrations/path").load();

    assertTrue(result.isErr());
    final Exception err = result.unwrapErr();
    assertTrue(err instanceof MigrationException);
    assertTrue(err.getMessage().contains("nonexistent/migrations/path"));
  }
}
