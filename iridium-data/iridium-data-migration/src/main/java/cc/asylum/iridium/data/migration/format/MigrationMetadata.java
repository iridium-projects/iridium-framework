package cc.asylum.iridium.data.migration.format;

import cc.asylum.iridium.data.migration.MigrationException;
import lombok.NonNull;

import java.util.Locale;
import java.util.Optional;

/**
 * Metadata parsed from a migration's {@code -- @metadata} section.
 *
 * @param description   an optional description overriding the file name description
 * @param transactional whether the migration should execute inside a transaction
 *                      (defaults to {@code true})
 */
public record MigrationMetadata(
    @NonNull Optional<String> description,
    boolean transactional) {

  /**
   * Default metadata when no {@code -- @metadata} section is declared:
   * no description override and {@code transactional = true}.
   */
  public static final MigrationMetadata DEFAULT = new MigrationMetadata(Optional.empty(), true);

  /**
   * Validates that {@code description}, when present, is non-blank.
   *
   * @param description   the optional description
   * @param transactional the transactional flag
   */
  public MigrationMetadata {
    if (description.isPresent() && description.get().isBlank()) {
      throw new IllegalArgumentException("description must not be blank when present");
    }
  }

  /**
   * Parses the raw body of a {@code -- @metadata} section.
   *
   * @param label identifier used in error messages
   * @param raw   the raw metadata section body
   * @return the parsed metadata
   * @throws MigrationException if any entry is malformed, duplicated, unknown, or invalid
   */
  static MigrationMetadata parse(final String label, final String raw) {
    String description = null;
    Boolean transactional = null;

    for (final String line : raw.split("\n", -1)) {
      String entry = line.strip();
      if (entry.startsWith("--")) {
        entry = entry.substring(2).strip();
      }
      if (entry.isEmpty()) {
        continue;
      }

      final int colon = entry.indexOf(':');
      if (colon <= 0) {
        throw error("Invalid metadata entry '", line.strip(), "' in migration ", label, "; expected 'key: value'");
      }

      final String key = entry.substring(0, colon).strip().toLowerCase(Locale.ROOT);
      final String value = entry.substring(colon + 1).strip();

      switch (key) {
        case "description" -> {
          if (description != null) {
            throw error("Duplicate metadata key 'description' in migration ", label);
          }
          if (value.isEmpty()) {
            throw error("Metadata 'description' must not be blank in migration ", label);
          }
          description = value;
        }
        case "transactional" -> {
          if (transactional != null) {
            throw error("Duplicate metadata key 'transactional' in migration ", label);
          }
          transactional = parseBoolean(label, value);
        }
        default -> throw error("Unknown metadata key '", key, "' in migration ", label);
      }
    }

    return new MigrationMetadata(Optional.ofNullable(description), transactional == null || transactional);
  }

  private static boolean parseBoolean(final String label, final String value) {
    if ("true".equalsIgnoreCase(value)) {
      return true;
    }
    if ("false".equalsIgnoreCase(value)) {
      return false;
    }
    throw error(
        "Invalid metadata 'transactional' value '", value,
        "' in migration ", label, "; expected 'true' or 'false'");
  }

  private static MigrationException error(final Object... parts) {
    final StringBuilder message = new StringBuilder();
    for (final Object part : parts) {
      message.append(part);
    }

    return new MigrationException(message.toString());
  }
}
