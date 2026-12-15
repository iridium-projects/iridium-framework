package cc.asylum.iridium.data.migration.format;

import cc.asylum.iridium.data.migration.MigrationException;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Validated sections extracted from a raw Iridium migration script.
 *
 * @param metadata the parsed metadata (or {@link MigrationMetadata#DEFAULT})
 * @param up       the non-blank forward script
 * @param down     the optional non-blank rollback script
 */
record MigrationSections(
    MigrationMetadata metadata,
    String up,
    Optional<String> down) {

  private static final Pattern DIRECTIVE_PATTERN =
      Pattern.compile("^--\\s*@([A-Za-z][A-Za-z0-9_-]*)\\s*$");

  /**
   * Splits and validates raw script content according to {@link MigrationSection} rules.
   *
   * @param label   identifier used in error messages
   * @param content the raw script content
   * @return the validated sections
   * @throws MigrationException if section structure, ordering, or content is invalid
   */
  static MigrationSections parse(final String label, final String content) {
    if (content == null || content.isBlank()) {
      throw error("Migration '", label, "' content must not be blank");
    }

    final Map<MigrationSection, StringBuilder> buffers = splitSections(label, content);

    for (final MigrationSection required : MigrationSection.values()) {
      if (required.required() && !buffers.containsKey(required)) {
        throw error("Missing required '", required.directive(), "' section in migration ", label);
      }
    }

    final MigrationMetadata metadata = buffers.containsKey(MigrationSection.METADATA)
        ? MigrationMetadata.parse(label, buffers.get(MigrationSection.METADATA).toString())
        : MigrationMetadata.DEFAULT;

    final String up = buffers.get(MigrationSection.UP).toString().strip();
    if (up.isEmpty()) {
      throw error("Migration '", label, "' up script must not be blank");
    }

    final Optional<String> down;
    if (buffers.containsKey(MigrationSection.DOWN)) {
      final String trimmed = buffers.get(MigrationSection.DOWN).toString().strip();
      if (trimmed.isEmpty()) {
        throw error(
            "Migration '", label, "' down script must not be blank when '",
            MigrationSection.DOWN.directive(), "' is declared");
      }
      down = Optional.of(trimmed);
    } else {
      down = Optional.empty();
    }

    return new MigrationSections(metadata, up, down);
  }

  private static Map<MigrationSection, StringBuilder> splitSections(
      final String label,
      final String content) {
    final String normalized = content.replace("\r\n", "\n").replace('\r', '\n');
    final Map<MigrationSection, StringBuilder> buffers = new EnumMap<>(MigrationSection.class);
    MigrationSection current = null;

    for (final String line : normalized.split("\n", -1)) {
      final String stripped = line.strip();
      final Matcher directive = DIRECTIVE_PATTERN.matcher(stripped);
      if (directive.matches()) {
        final MigrationSection next = MigrationSection.fromKeyword(directive.group(1))
            .orElseThrow(() -> error("Unknown directive '@", directive.group(1), "' in migration ", label));

        if (buffers.containsKey(next)) {
          throw error("Duplicate '", next.directive(), "' directive in migration ", label);
        }
        if (current != null && next.ordinal() < current.ordinal()) {
          throw error(
              "'", next.directive(), "' must appear before '",
              current.directive(), "' in migration ", label);
        }

        current = next;
        buffers.put(current, new StringBuilder());
        continue;
      }

      if (current == null) {
        if (!stripped.isEmpty() && !stripped.startsWith("--")) {
          throw error(
              "Unexpected statements before '", MigrationSection.UP.directive(),
              "' in migration ", label);
        }
        continue;
      }

      final StringBuilder buffer = buffers.get(current);
      if (!buffer.isEmpty()) {
        buffer.append('\n');
      }
      buffer.append(line);
    }

    return buffers;
  }

  private static MigrationException error(final Object... parts) {
    final StringBuilder message = new StringBuilder();
    for (final Object part : parts) {
      message.append(part);
    }
    return new MigrationException(message.toString());
  }
}
