package cc.asylum.iridium.data.migration.format;

import cc.asylum.iridium.core.result.Result;
import cc.asylum.iridium.core.result.Unit;
import cc.asylum.iridium.data.migration.Migration;
import cc.asylum.iridium.data.migration.MigrationException;
import cc.asylum.iridium.data.migration.MigrationVersion;
import lombok.NonNull;

/**
 * Entry point for validating, parsing, and formatting Iridium's native
 * migration files.
 *
 * <p>Files follow {@link MigrationFileName} ({@code <yyyy_MM_dd_NNN>__<description>.sql})
 * and contain ordered {@link MigrationSection} blocks: optional {@code -- @metadata},
 * required {@code -- @up}, and optional {@code -- @down}.
 */
public final class MigrationFormat {

  /**
   * Canonical directive header starting the optional metadata section.
   */
  public static final String METADATA_DIRECTIVE = MigrationSection.METADATA.directive();

  /**
   * Canonical directive header starting the required forward migration section.
   */
  public static final String UP_DIRECTIVE = MigrationSection.UP.directive();

  /**
   * Canonical directive header starting the optional rollback migration section.
   */
  public static final String DOWN_DIRECTIVE = MigrationSection.DOWN.directive();

  private MigrationFormat() {
  }

  /**
   * Returns whether the given file name matches Iridium's migration naming convention.
   *
   * @param fileName the simple file name to test
   * @return {@code true} when the file name is valid
   */
  public static boolean isMigrationFile(final String fileName) {
    return MigrationFileName.isValid(fileName);
  }

  /**
   * Validates an Iridium migration file name and its raw script content.
   *
   * @param fileName the migration file name
   * @param content  the raw migration script content
   * @return {@link Unit#INSTANCE} when valid, or an error describing the violation
   */
  public static Result<Unit, Exception> validate(final String fileName, final String content) {
    return parse(fileName, content).map(ignored -> Unit.INSTANCE);
  }

  /**
   * Validates raw Iridium migration script content without requiring a file name.
   *
   * @param content the raw migration script content
   * @return {@link Unit#INSTANCE} when valid, or an error describing the violation
   */
  public static Result<Unit, Exception> validateContent(final String content) {
    return Result.of(() -> {
      MigrationSections.parse("migration", content);
      return Unit.INSTANCE;
    });
  }

  /**
   * Parses a migration from an Iridium file name and its raw text content.
   *
   * @param fileName the migration file name (e.g. {@code 2026_12_13_001__create_users.sql})
   * @param content  the raw migration script content
   * @return the parsed {@link Migration}, or an error if invalid
   */
  public static Result<Migration, Exception> parse(final String fileName, final String content) {
    return Result.of(() -> {
      final MigrationFileName parsedName = MigrationFileName.parse(fileName);
      return buildMigration(parsedName.version(), parsedName.description(), content);
    });
  }

  /**
   * Parses a migration from an explicit version and raw Iridium script content
   * whose {@code -- @metadata} section provides a {@code description}.
   *
   * @param version the migration version
   * @param content the raw migration script content
   * @return the parsed {@link Migration}, or an error if invalid
   */
  public static Result<Migration, Exception> parse(
    final @NonNull MigrationVersion version,
    final String content) {
    return Result.of(() -> {
      final MigrationSections sections = MigrationSections.parse(version.value(), content);
      final String description = sections.metadata().description().orElseThrow(() -> {

        final String message = new StringBuilder("Migration '")
          .append(version)
          .append("' must declare a description in '")
          .append(METADATA_DIRECTIVE)
          .append('\'')
          .toString();

        return new MigrationException(message);
      });

      return Migration.of(
        version, description, sections.up(),
        sections.down().orElse(null), sections.metadata().transactional());
    });
  }

  /**
   * Parses a migration from explicit metadata and raw Iridium script content.
   *
   * <p>If the script declares a {@code description} inside {@code -- @metadata},
   * it takes precedence over the fallback {@code description} parameter.
   *
   * @param version     the migration version
   * @param description the fallback human-readable description
   * @param content     the raw migration script content
   * @return the parsed {@link Migration}, or an error if invalid
   */
  public static Result<Migration, Exception> parse(
    final @NonNull MigrationVersion version,
    final String description,
    final String content) {
    return Result.of(() -> buildMigration(version, description, content));
  }

  /**
   * Formats a {@link Migration} into Iridium's canonical script representation,
   * including {@code -- @metadata}, {@code -- @up}, and optional {@code -- @down}.
   *
   * @param migration the migration to format
   * @return the formatted script text
   */
  public static String format(final @NonNull Migration migration) {
    final StringBuilder output = new StringBuilder()
      .append(METADATA_DIRECTIVE).append('\n')
      .append("-- description: ").append(migration.description()).append('\n')
      .append("-- transactional: ").append(migration.transactional()).append('\n')
      .append('\n')
      .append(UP_DIRECTIVE).append('\n')
      .append(migration.up()).append('\n');

    migration.down().ifPresent(down ->
      output.append('\n')
        .append(DOWN_DIRECTIVE)
        .append('\n')
        .append(down)
        .append('\n'));

    return output.toString();
  }

  /**
   * Formats a {@link Migration} into its canonical Iridium file name.
   *
   * @param migration the migration to name
   * @return the canonical file name (e.g. {@code 2026_12_13_001__create_users.sql})
   */
  public static String formatFileName(final @NonNull Migration migration) {
    return MigrationFileName.format(migration);
  }

  /**
   * Formats a version and description into a canonical Iridium migration file name.
   *
   * @param version     the migration version
   * @param description the human-readable description
   * @return the canonical file name
   */
  public static String formatFileName(
    final @NonNull MigrationVersion version,
    final @NonNull String description) {

    return MigrationFileName.format(version, description);
  }

  private static Migration buildMigration(
    final MigrationVersion version,
    final String fallbackDescription,
    final String content) {
    final MigrationSections sections = MigrationSections.parse(version.value(), content);
    final String description = sections.metadata().description()
      .orElse(fallbackDescription == null ? "" : fallbackDescription.strip());

    if (description.isBlank()) {
      throw new MigrationException("Migration description must not be blank");
    }

    return Migration.of(
      version,
      description,
      sections.up(),
      sections.down().orElse(null),
      sections.metadata().transactional());
  }
}
