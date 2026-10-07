package cc.asylum.iridium.event.exception;

public class QueueOverflowException extends RuntimeException {

  @Override
  public synchronized Throwable fillInStackTrace() {
    return this;
  }
}
