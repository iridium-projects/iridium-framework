package cc.asylum.iridium.event.exception;

/**
 * Raised when an event cannot be published because its lane queue is full.
 */
public class QueueOverflowException extends RuntimeException {

  /**
   * Returns this exception without capturing a stack trace.
   */
  @Override
  public synchronized Throwable fillInStackTrace() {
    return this;
  }
}
