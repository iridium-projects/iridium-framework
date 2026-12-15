package cc.asylum.iridium.data.migration.format;

import cc.asylum.iridium.core.result.Result;
import cc.asylum.iridium.data.migration.Migration;
import cc.asylum.iridium.data.migration.MigrationVersion;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class MigrationFormatTest {

  @Test
  void parsesMetadataUpAndDownSections() {
    final String content = """
        -- @metadata
        -- description: Create the users table
        -- transactional: false

        -- @up
        CREATE TABLE users (
          id BIGINT PRIMARY KEY
        );

        -- @down
        DROP TABLE users;
        """;

    final Result<Migration, Exception> result =
        MigrationFormat.parse("2026_12_13_001__create_users.sql", content);

    assertTrue(result.isOk());
    final Migration migration = result.unwrap();
    assertEquals(MigrationVersion.of(2026, 12, 13, 1), migration.version());
    assertEquals("Create the users table", migration.description());
    assertFalse(migration.transactional());
    assertEquals("CREATE TABLE users (\n  id BIGINT PRIMARY KEY\n);", migration.up());
    assertEquals(Optional.of("DROP TABLE users;"), migration.down());
    assertTrue(migration.reversible());
    assertFalse(migration.checksum().isBlank());
  }

  @Test
  void parsesForwardOnlyMigrationWithOptionalMetadataAndDownOmitted() {
    final String content = """
        -- @up
        CREATE INDEX idx_users_email ON users(email);
        """;

    final Result<Migration, Exception> result =
        MigrationFormat.parse("2026_12_13_002__add-email-index.sql", content);

    assertTrue(result.isOk());
    final Migration migration = result.unwrap();
    assertEquals("add email index", migration.description());
    assertTrue(migration.transactional());
    assertEquals("CREATE INDEX idx_users_email ON users(email);", migration.up());
    assertEquals(Optional.empty(), migration.down());
    assertFalse(migration.reversible());
  }

  @Test
  void parsesMetadataWithoutCommentPrefixAndCaseInsensitiveDirectives() {
    final String content =
        "--@METADATA\r\ndescription: Custom desc\r\ntransactional: TRUE\r\n"
            + "--@UP\r\nCREATE TABLE a (id INT);\r\n"
            + "--  @DOWN  \r\nDROP TABLE a;\r\n";

    final Result<Migration, Exception> result =
        MigrationFormat.parse(MigrationVersion.of(2026, 12, 13, 3), content);

    assertTrue(result.isOk());
    final Migration migration = result.unwrap();
    assertEquals("Custom desc", migration.description());
    assertTrue(migration.transactional());
    assertEquals("CREATE TABLE a (id INT);", migration.up());
    assertEquals(Optional.of("DROP TABLE a;"), migration.down());
  }

  @Test
  void formatsAndRoundTripsMigration() {
    final Migration original = Migration.of(
        MigrationVersion.of(2026, 12, 13, 1),
        "create users",
        "CREATE TABLE users (id BIGINT PRIMARY KEY);",
        "DROP TABLE users;",
        false);

    final String fileName = MigrationFormat.formatFileName(original);
    final String formatted = MigrationFormat.format(original);

    assertEquals("2026_12_13_001__create_users.sql", fileName);
    assertTrue(MigrationFormat.validate(fileName, formatted).isOk());
    final Migration roundTripped = MigrationFormat.parse(fileName, formatted).unwrap();
    assertEquals(original, roundTripped);
  }

  @Test
  void checksumChangesWhenScriptsOrTransactionalFlagChange() {
    final MigrationVersion version = MigrationVersion.of(2026, 12, 13, 1);
    final Migration first = Migration.of(version, "desc", "CREATE TABLE a (id INT);", "DROP TABLE a;", true);
    final Migration same = Migration.of(version, "desc", "CREATE TABLE a (id INT);", "DROP TABLE a;", true);
    final Migration differentUp = Migration.of(version, "desc", "CREATE TABLE b (id INT);", "DROP TABLE a;", true);
    final Migration differentDown = Migration.of(version, "desc", "CREATE TABLE a (id INT);", "DROP TABLE b;", true);
    final Migration nonTransactional = Migration.of(version, "desc", "CREATE TABLE a (id INT);", "DROP TABLE a;", false);

    assertEquals(first.checksum(), same.checksum());
    assertNotEquals(first.checksum(), differentUp.checksum());
    assertNotEquals(first.checksum(), differentDown.checksum());
    assertNotEquals(first.checksum(), nonTransactional.checksum());
  }

  @Test
  void validatesSectionExistenceAndOrderingRules() {
    assertTrue(MigrationFormat.validateContent("-- @up\nSELECT 1;").isOk());
    assertTrue(MigrationFormat.validateContent("-- @up\nSELECT 1;\n-- @down\nSELECT 2;").isOk());
    assertTrue(MigrationFormat.validateContent(
        "-- @metadata\n-- transactional: false\n-- @up\nSELECT 1;").isOk());

    // @up is required
    assertTrue(MigrationFormat.validateContent("CREATE TABLE users (id INT);").isErr());
    assertTrue(MigrationFormat.validateContent("-- @metadata\n-- description: only meta").isErr());

    // @up must come before @down
    assertTrue(MigrationFormat.validateContent("-- @down\nDROP TABLE x;").isErr());
    assertTrue(MigrationFormat.validateContent("-- @down\nDROP TABLE x;\n-- @up\nCREATE TABLE x (id INT);").isErr());

    // @metadata must come before @up
    assertTrue(MigrationFormat.validateContent("-- @up\nSELECT 1;\n-- @metadata\n-- transactional: false").isErr());

    // Empty @up or empty declared @down
    assertTrue(MigrationFormat.validateContent("-- @up\n\n-- @down\nDROP TABLE x;").isErr());
    assertTrue(MigrationFormat.validateContent("-- @up\nSELECT 1;\n-- @down\n   ").isErr());

    // Duplicates and unknown directives
    assertTrue(MigrationFormat.validateContent("-- @up\nSELECT 1;\n-- @up\nSELECT 2;").isErr());
    assertTrue(MigrationFormat.validateContent("-- @up\nSELECT 1;\n-- @down\nDROP a;\n-- @down\nDROP b;").isErr());
    assertTrue(MigrationFormat.validateContent("-- @metadata\n-- @metadata\n-- @up\nSELECT 1;").isErr());
    assertTrue(MigrationFormat.validateContent("-- @rollback\nDROP TABLE x;\n-- @up\nSELECT 1;").isErr());
    assertTrue(MigrationFormat.validateContent("SELECT 1;\n-- @up\nSELECT 2;").isErr());
  }

  @Test
  void validatesMetadataEntries() {
    assertTrue(MigrationFormat.validateContent(
        "-- @metadata\n-- description: \n-- @up\nSELECT 1;").isErr());
    assertTrue(MigrationFormat.validateContent(
        "-- @metadata\n-- transactional: maybe\n-- @up\nSELECT 1;").isErr());
    assertTrue(MigrationFormat.validateContent(
        "-- @metadata\n-- author: alice\n-- @up\nSELECT 1;").isErr());
    assertTrue(MigrationFormat.validateContent(
        "-- @metadata\n-- malformed line without colon\n-- @up\nSELECT 1;").isErr());
    assertTrue(MigrationFormat.validateContent(
        "-- @metadata\n-- description: one\n-- description: two\n-- @up\nSELECT 1;").isErr());
    assertTrue(MigrationFormat.validateContent(
        "-- @metadata\n-- transactional: true\n-- transactional: false\n-- @up\nSELECT 1;").isErr());
  }

  @Test
  void identifiesValidAndInvalidFileNames() {
    assertTrue(MigrationFormat.isMigrationFile("2026_12_13_001__create_users.sql"));
    assertTrue(MigrationFormat.isMigrationFile("2026_12_13_002__add-index.sql"));
    assertFalse(MigrationFormat.isMigrationFile("README.txt"));
    assertFalse(MigrationFormat.isMigrationFile("V1__init.sql"));
    assertFalse(MigrationFormat.isMigrationFile("2026_13_01_001__invalid_month.sql"));
    assertFalse(MigrationFormat.isMigrationFile("2026_12_13_001__missing_ext.txt"));
    assertFalse(MigrationFormat.isMigrationFile(null));
  }
}
