package cc.asylum.iridium.data.migration;

import lombok.NonNull;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.Optional;

/**
 * A declarative, backend-agnostic database migration in Iridium's format.
 *
 * <p>A migration is uniquely identified and ordered by its {@link #version()},
 * carries a human-readable {@link #description()}, declares whether it should
 * execute inside a transaction ({@link #transactional()}), defines a forward
 * {@link #up()} script, optionally defines a rollback {@link #down()} script,
 * and includes a deterministic {@link #checksum()} for integrity verification.
 *
 * <p>Migrations are adapted to concrete execution engines (such as Flyway or
 * Liquibase) through a {@link cc.asylum.iridium.data.migration.format.MigrationFormatAdapter}.
 *
 * @param version       the migration version, used for identity and ordering
 * @param description   a short, human-readable description
 * @param transactional whether this migration should run inside a transaction
 * @param up            the forward migration script
 * @param down          the optional rollback script
 * @param checksum      the SHA-256 hex digest of the migration scripts and transactional flag
 */
public record Migration(
    @NonNull MigrationVersion version,
    @NonNull String description,
    boolean transactional,
    @NonNull String up,
    @NonNull Optional<String> down,
    @NonNull String checksum) implements Comparable<Migration> {

  private static final Comparator<Migration> BY_VERSION =
      Comparator.comparing(Migration::version);

  /**
   * Validates all migration fields.
   *
   * @param version       the migration version
   * @param description   the human-readable description
   * @param transactional whether this migration runs in a transaction
   * @param up            the forward migration script
   * @param down          the optional rollback script
   * @param checksum      the integrity checksum
   */
  public Migration {
    if (description.isBlank()) {
      throw new IllegalArgumentException("description must not be blank");
    }
    if (up.isBlank()) {
      throw new IllegalArgumentException("up script must not be blank");
    }
    if (down.isPresent() && down.get().isBlank()) {
      throw new IllegalArgumentException("down script must not be blank when present");
    }
    if (checksum.isBlank()) {
      throw new IllegalArgumentException("checksum must not be blank");
    }
  }

  /**
   * Creates a transactional, forward-only migration and computes its checksum.
   *
   * @param version     the migration version
   * @param description a short, human-readable description
   * @param up          the forward migration script
   * @return the new migration
   */
  public static Migration of(
      final @NonNull MigrationVersion version,
      final @NonNull String description,
      final @NonNull String up) {
    return of(version, description, up, null, true);
  }

  /**
   * Creates a transactional migration with an optional rollback script and computes its checksum.
   *
   * @param version     the migration version
   * @param description a short, human-readable description
   * @param up          the forward migration script
   * @param down        the rollback script, or {@code null} / blank if none
   * @return the new migration
   */
  public static Migration of(
      final @NonNull MigrationVersion version,
      final @NonNull String description,
      final @NonNull String up,
      final String down) {
    return of(version, description, up, down, true);
  }

  /**
   * Creates a migration with an optional rollback script and explicit transactional
   * setting, computing its checksum.
   *
   * @param version       the migration version
   * @param description   a short, human-readable description
   * @param up            the forward migration script
   * @param down          the rollback script, or {@code null} / blank if none
   * @param transactional whether this migration should execute inside a transaction
   * @return the new migration
   */
  public static Migration of(
      final @NonNull MigrationVersion version,
      final @NonNull String description,
      final @NonNull String up,
      final String down,
      final boolean transactional) {
    final String normalizedUp = up.strip();
    final Optional<String> normalizedDown = Optional.ofNullable(down)
        .map(String::strip)
        .filter(script -> !script.isEmpty());
    final String digest = computeChecksum(normalizedUp, normalizedDown.orElse(""), transactional);
    return new Migration(version, description, transactional, normalizedUp, normalizedDown, digest);
  }

  /**
   * Returns whether this migration defines a rollback script.
   *
   * @return {@code true} when a {@link #down()} script is present
   */
  public boolean reversible() {
    return down.isPresent();
  }

  /**
   * Compares migrations chronologically by their {@link #version()}.
   *
   * @param other the migration to compare against
   * @return a negative, zero, or positive value
   */
  @Override
  public int compareTo(final @NonNull Migration other) {
    return version.compareTo(other.version());
  }

  /**
   * Returns a comparator that orders migrations chronologically by version.
   *
   * @return a comparator ordering by {@link #version()}
   */
  public static Comparator<Migration> byVersion() {
    return BY_VERSION;
  }

  private static String computeChecksum(
      final String up,
      final String down,
      final boolean transactional) {
    try {
      final MessageDigest digest = MessageDigest.getInstance("SHA-256");
      digest.update(up.getBytes(StandardCharsets.UTF_8));
      digest.update((byte) 0);
      digest.update(down.getBytes(StandardCharsets.UTF_8));
      digest.update((byte) 0);
      digest.update((byte) (transactional ? 1 : 0));
      return HexFormat.of().formatHex(digest.digest());
    } catch (final NoSuchAlgorithmException exception) {
      throw new IllegalStateException("SHA-256 algorithm unavailable", exception);
    }
  }
}
