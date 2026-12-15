package cc.asylum.iridium.event.exception;

/**
 * Raised when publishing an event type that has no registered definition.
 */
public final class UnknownEventException extends RuntimeException {

  /**
   * Creates the exception for the event type.
   *
   * @param type the unknown event type
   */
  public UnknownEventException(final Class<?> type) {
    super(type == null ? "null" : type.getName());
  }

  /**
   * Returns this exception without capturing a stack trace.
   */
  @Override
  public synchronized Throwable fillInStackTrace() {
    return this;
  }
}
