package cc.asylum.iridium.data.migration;

/**
 * Exception raised when parsing, loading, adapting, or executing migrations fails.
 */
public class MigrationException extends RuntimeException {

  /**
   * Creates a new migration exception with the given message.
   *
   * @param message a description of the failure
   */
  public MigrationException(final String message) {
    super(message);
  }

  /**
   * Creates a new migration exception with the given message and cause.
   *
   * @param message a description of the failure
   * @param cause the underlying cause
   */
  public MigrationException(final String message, final Throwable cause) {
    super(message, cause);
  }
}
