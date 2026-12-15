package cc.asylum.iridium.data.migration.result;

import cc.asylum.iridium.data.migration.Migration;
import lombok.NonNull;

/**
 * A migration that failed during a run, together with its cause.
 *
 * @param migration the migration that failed
 * @param cause     the exception that aborted the migration
 */
public record MigrationFailure(
    @NonNull Migration migration,
    @NonNull Exception cause) {
}
