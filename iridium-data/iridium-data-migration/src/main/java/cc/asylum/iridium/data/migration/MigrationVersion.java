package cc.asylum.iridium.data.migration;

import cc.asylum.iridium.core.result.Result;
import lombok.NonNull;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.Comparator;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A migration version in the canonical {@code yyyy_MM_dd_NNN} format.
 *
 * <p>A version combines a calendar date and a per-day sequence number. The
 * date identifies the day a migration was authored; the sequence orders the
 * migrations written on that day. The canonical {@link #value()} form is
 * {@code 2026_12_13_001}, with the sequence zero-padded to at least three digits.
 *
 * <p>Versions compare chronologically: by date first, then by sequence.
 *
 * @param date     the calendar date of the version
 * @param sequence the non-negative per-day sequence number
 */
public record MigrationVersion(@NonNull LocalDate date, int sequence) implements Comparable<MigrationVersion> {

  private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter
      .ofPattern("uuuu_MM_dd", Locale.ROOT)
      .withResolverStyle(ResolverStyle.STRICT);

  private static final Pattern VERSION_PATTERN =
      Pattern.compile("^(\\d{4}_\\d{2}_\\d{2})_(\\d+)$");

  private static final Comparator<MigrationVersion> ORDER = Comparator
      .comparing(MigrationVersion::date)
      .thenComparingInt(MigrationVersion::sequence);

  /**
   * Validates that {@code sequence} is non-negative.
   *
   * @param date     the calendar date of the version
   * @param sequence the per-day sequence number
   */
  public MigrationVersion {
    if (sequence < 0) {
      throw new IllegalArgumentException("sequence must not be negative");
    }
  }

  /**
   * Creates a migration version from a date and per-day sequence number.
   *
   * @param date     the calendar date
   * @param sequence the non-negative per-day sequence number
   * @return the migration version
   */
  public static MigrationVersion of(final @NonNull LocalDate date, final int sequence) {
    return new MigrationVersion(date, sequence);
  }

  /**
   * Creates a migration version from date components and a per-day sequence number.
   *
   * @param year     the four-digit year
   * @param month    the month of year (1-12)
   * @param day      the day of month (1-31)
   * @param sequence the non-negative per-day sequence number
   * @return the migration version
   */
  public static MigrationVersion of(
      final int year,
      final int month,
      final int day,
      final int sequence) {
    return new MigrationVersion(LocalDate.of(year, month, day), sequence);
  }

  /**
   * Parses a version from its {@code yyyy_MM_dd_NNN} string form.
   *
   * @param raw the raw version string
   * @return the parsed version
   * @throws IllegalArgumentException if the string is blank, malformed, has an
   *                                  invalid calendar date, or has an out-of-range sequence
   */
  public static MigrationVersion parse(final String raw) {
    return tryParse(raw).unwrapOrElse(error -> {
      throw new IllegalArgumentException(error.getMessage(), error);
    });
  }

  /**
   * Attempts to parse a version from its {@code yyyy_MM_dd_NNN} string form.
   *
   * @param raw the raw version string
   * @return the parsed version, or an error describing the failure
   */
  public static Result<MigrationVersion, Exception> tryParse(final String raw) {
    return Result.of(() -> {
      if (raw == null || raw.isBlank()) {
        throw new MigrationException("Migration version must not be blank");
      }

      final Matcher matcher = VERSION_PATTERN.matcher(raw);
      if (!matcher.matches()) {
        final String message = new StringBuilder("Invalid migration version '")
            .append(raw)
            .append('\'')
            .toString();
        throw new MigrationException(message);
      }

      final LocalDate parsedDate = LocalDate.parse(matcher.group(1), DATE_FORMAT);
      final int parsedSequence = Integer.parseInt(matcher.group(2));
      return new MigrationVersion(parsedDate, parsedSequence);
    });
  }

  /**
   * Returns the canonical {@code yyyy_MM_dd_NNN} form of this version.
   *
   * @return the canonical string form, with the sequence zero-padded to at least three digits
   */
  public String value() {
    return "%s_%03d".formatted(DATE_FORMAT.format(date), sequence);
  }

  /**
   * Returns whether this version precedes the given version chronologically.
   *
   * @param other the version to compare against
   * @return {@code true} when this version is earlier than {@code other}
   */
  public boolean isBefore(final @NonNull MigrationVersion other) {
    return compareTo(other) < 0;
  }

  /**
   * Returns whether this version follows the given version chronologically.
   *
   * @param other the version to compare against
   * @return {@code true} when this version is later than {@code other}
   */
  public boolean isAfter(final @NonNull MigrationVersion other) {
    return compareTo(other) > 0;
  }

  /**
   * Compares versions chronologically: by date, then by sequence.
   *
   * @param other the version to compare against
   * @return a negative, zero, or positive value
   */
  @Override
  public int compareTo(final @NonNull MigrationVersion other) {
    return ORDER.compare(this, other);
  }

  /**
   * Returns the canonical string form.
   *
   * @return {@link #value()}
   */
  @Override
  public String toString() {
    return value();
  }
}
