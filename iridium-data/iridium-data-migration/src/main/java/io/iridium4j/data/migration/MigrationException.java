package io.iridium4j.data.migration;

import io.iridium4j.data.migration.result.MigrationResult;

import java.util.Optional;

/**
 * Exception raised when parsing, loading, adapting, or executing migrations fails.
 */
public class MigrationException extends RuntimeException {

  private final transient MigrationResult partialResult;

  /**
   * Creates a new migration exception with the given message.
   *
   * @param message a description of the failure
   */
  public MigrationException(final String message) {
    this(message, null, null);
  }

  /**
   * Creates a new migration exception with the given message and cause.
   *
   * @param message a description of the failure
   * @param cause   the underlying cause
   */
  public MigrationException(final String message, final Throwable cause) {
    this(message, cause, null);
  }

  /**
   * Creates a new migration exception with the given message, cause, and partial run result.
   *
   * @param message       a description of the failure
   * @param cause         the underlying cause
   * @param partialResult the partial migration result captured before failure, or {@code null}
   */
  public MigrationException(
    final String message,
    final Throwable cause,
    final MigrationResult partialResult
  ) {
    super(message, cause);
    this.partialResult = partialResult;
  }

  /**
   * Returns the partial migration result captured when a run failed mid-execution.
   *
   * @return the partial result, or empty when no execution result was produced
   */
  public Optional<MigrationResult> partialResult() {
    return Optional.ofNullable(this.partialResult);
  }
}
