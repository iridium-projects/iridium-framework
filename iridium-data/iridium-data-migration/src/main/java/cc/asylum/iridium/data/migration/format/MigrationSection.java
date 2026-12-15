package cc.asylum.iridium.data.migration.format;

import java.util.Locale;
import java.util.Optional;

/**
 * Sections recognized in Iridium's migration script format, declared in their
 * required order of appearance: {@link #METADATA}, {@link #UP}, {@link #DOWN}.
 */
public enum MigrationSection {

  /**
   * Optional metadata block declaring {@code description} and {@code transactional}.
   */
  METADATA("metadata", "-- @metadata", false),

  /**
   * Required forward migration script section.
   */
  UP("up", "-- @up", true),

  /**
   * Optional rollback migration script section.
   */
  DOWN("down", "-- @down", false);

  private final String keyword;
  private final String directive;
  private final boolean required;

  MigrationSection(final String keyword, final String directive, final boolean required) {
    this.keyword = keyword;
    this.directive = directive;
    this.required = required;
  }

  /**
   * Returns the canonical directive line for this section (for example, {@code "-- @up"}).
   *
   * @return the directive header
   */
  public String directive() {
    return directive;
  }

  /**
   * Returns whether this section must be present in every valid migration script.
   *
   * @return {@code true} when the section is required
   */
  public boolean required() {
    return required;
  }

  /**
   * Resolves a directive keyword (case-insensitively) to its {@link MigrationSection}.
   *
   * @param rawKeyword the keyword following {@code @}
   * @return the matching section, or empty if unrecognized
   */
  public static Optional<MigrationSection> fromKeyword(final String rawKeyword) {
    final String normalized = rawKeyword.toLowerCase(Locale.ROOT);
    for (final MigrationSection section : values()) {
      if (section.keyword.equals(normalized)) {
        return Optional.of(section);
      }
    }

    return Optional.empty();
  }
}
