package cc.asylum.iridium.data.repository;

/**
 * Exception raised when a repository persistence or query operation fails.
 */
public class RepositoryException extends RuntimeException {

  /**
   * Creates a new repository exception with the given message.
   *
   * @param message a description of the failure
   */
  public RepositoryException(final String message) {
    super(message);
  }

  /**
   * Creates a new repository exception with the given message and cause.
   *
   * @param message a description of the failure
   * @param cause   the underlying cause
   */
  public RepositoryException(final String message, final Throwable cause) {
    super(message, cause);
  }
}
