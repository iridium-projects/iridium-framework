package cc.asylum.iridium.event.exception;

public final class UnknownEventException extends RuntimeException {

  public UnknownEventException(final Class<?> type) {
    super(type == null ? "null" : type.getName());
  }

  @Override
  public synchronized Throwable fillInStackTrace() {
    return this;
  }
}
