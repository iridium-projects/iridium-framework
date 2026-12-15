package cc.asylum.iridium.data.migration.format;

import cc.asylum.iridium.data.migration.Migration;
import cc.asylum.iridium.data.migration.MigrationException;
import cc.asylum.iridium.data.migration.MigrationVersion;
import lombok.NonNull;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parsed representation of an Iridium migration file name in the canonical
 * {@code <yyyy_MM_dd_NNN>__<description>.sql} convention.
 *
 * @param version     the parsed migration version
 * @param description the normalized human-readable description
 */
public record MigrationFileName(
    @NonNull MigrationVersion version,
    @NonNull String description) {

  /**
   * File extension for Iridium migration files.
   */
  public static final String EXTENSION = ".sql";

  private static final Pattern PATTERN =
      Pattern.compile("^(\\d{4}_\\d{2}_\\d{2}_\\d+)__([A-Za-z0-9][A-Za-z0-9_-]*)\\.sql$");

  private static final Pattern SEPARATORS = Pattern.compile("[_\\-\\s]+");

  /**
   * Returns whether the given file name matches Iridium's migration naming convention.
   *
   * @param fileName the simple file name to check
   * @return {@code true} when valid
   */
  public static boolean isValid(final String fileName) {
    if (fileName == null || fileName.isBlank()) {
      return false;
    }
    final Matcher matcher = PATTERN.matcher(fileName);
    return matcher.matches() && MigrationVersion.tryParse(matcher.group(1)).isOk();
  }

  /**
   * Parses an Iridium migration file name into its version and description.
   *
   * @param fileName the simple file name
   * @return the parsed file name
   * @throws MigrationException if the file name is blank or malformed
   */
  public static MigrationFileName parse(final String fileName) {
    if (fileName == null || fileName.isBlank()) {
      throw new MigrationException("Migration file name must not be blank");
    }

    final Matcher matcher = PATTERN.matcher(fileName);
    if (!matcher.matches()) {
      final String message = new StringBuilder("Invalid migration file name '")
          .append(fileName)
          .append("'; expected '<yyyy_MM_dd_NNN>__<description>.sql'")
          .toString();
      throw new MigrationException(message);
    }

    final MigrationVersion version = MigrationVersion.parse(matcher.group(1));
    final String description = SEPARATORS.matcher(matcher.group(2)).replaceAll(" ").strip();
    return new MigrationFileName(version, description);
  }

  /**
   * Formats a {@link Migration} into its canonical file name.
   *
   * @param migration the migration to name
   * @return the canonical file name
   */
  public static String format(final @NonNull Migration migration) {
    return format(migration.version(), migration.description());
  }

  /**
   * Formats a version and description into a canonical migration file name.
   *
   * @param version     the migration version
   * @param description the human-readable description
   * @return the canonical file name
   */
  public static String format(
      final @NonNull MigrationVersion version,
      final @NonNull String description) {
    if (description.isBlank()) {
      throw new IllegalArgumentException("description must not be blank");
    }

    final String slug = SEPARATORS
        .matcher(description.strip().toLowerCase(Locale.ROOT))
        .replaceAll("_")
        .replaceAll("[^a-z0-9_]", "");

    if (slug.isEmpty()) {
      throw new IllegalArgumentException("description must contain alphanumeric characters");
    }

    return new StringBuilder(version.value())
        .append("__")
        .append(slug)
        .append(EXTENSION)
        .toString();
  }
}
