package cc.asylum.iridium.log;

import org.slf4j.Marker;
import org.slf4j.event.Level;
import org.slf4j.helpers.AbstractLogger;
import org.slf4j.helpers.MessageFormatter;

/**
 * SLF4J logger that writes events to {@link LoggerFormat} when their level is
 * at or above a fixed threshold.
 */
public final class Logger extends AbstractLogger {

  private final int threshold;
  private final String name;

  /**
   * Creates a logger with the given name and minimum enabled level.
   *
   * @param name the logger name
   * @param threshold the lowest enabled {@link Level#toInt() level value}
   */
  public Logger(final String name, final int threshold) {
    this.name = name;
    this.threshold = threshold;
  }

  /**
   * Returns whether trace logging is enabled.
   *
   * @return {@code true} if trace events are logged
   */
  @Override
  public boolean isTraceEnabled() {
    return isEnabled(Level.TRACE);
  }

  /**
   * Returns whether trace logging is enabled; the marker is ignored.
   *
   * @param marker the ignored marker
   * @return {@code true} if trace events are logged
   */
  @Override
  public boolean isTraceEnabled(final Marker marker) {
    return isTraceEnabled();
  }

  /**
   * Returns whether debug logging is enabled.
   *
   * @return {@code true} if debug events are logged
   */
  @Override
  public boolean isDebugEnabled() {
    return isEnabled(Level.DEBUG);
  }

  /**
   * Returns whether debug logging is enabled; the marker is ignored.
   *
   * @param marker the ignored marker
   * @return {@code true} if debug events are logged
   */
  @Override
  public boolean isDebugEnabled(final Marker marker) {
    return isDebugEnabled();
  }

  /**
   * Returns whether info logging is enabled.
   *
   * @return {@code true} if info events are logged
   */
  @Override
  public boolean isInfoEnabled() {
    return isEnabled(Level.INFO);
  }

  /**
   * Returns whether info logging is enabled; the marker is ignored.
   *
   * @param marker the ignored marker
   * @return {@code true} if info events are logged
   */
  @Override
  public boolean isInfoEnabled(final Marker marker) {
    return isInfoEnabled();
  }

  /**
   * Returns whether warn logging is enabled.
   *
   * @return {@code true} if warn events are logged
   */
  @Override
  public boolean isWarnEnabled() {
    return isEnabled(Level.WARN);
  }

  /**
   * Returns whether warn logging is enabled; the marker is ignored.
   *
   * @param marker the ignored marker
   * @return {@code true} if warn events are logged
   */
  @Override
  public boolean isWarnEnabled(final Marker marker) {
    return isWarnEnabled();
  }

  /**
   * Returns whether error logging is enabled.
   *
   * @return {@code true} if error events are logged
   */
  @Override
  public boolean isErrorEnabled() {
    return isEnabled(Level.ERROR);
  }

  /**
   * Returns whether error logging is enabled; the marker is ignored.
   *
   * @param marker the ignored marker
   * @return {@code true} if error events are logged
   */
  @Override
  public boolean isErrorEnabled(final Marker marker) {
    return isErrorEnabled();
  }

  /**
   * Returns the fully qualified caller class name reported to SLF4J.
   *
   * @return the logger class name
   */
  @Override
  protected String getFullyQualifiedCallerName() {
    return Logger.class.getName();
  }

  /**
   * Formats and writes a normalized SLF4J logging call.
   *
   * @param level the event level
   * @param marker the marker, or {@code null}
   * @param message the message pattern
   * @param arguments the message arguments
   * @param throwable the explicit throwable, or {@code null}
   */
  @Override
  protected void handleNormalizedLoggingCall(
      final Level level,
      final Marker marker,
      final String message,
      final Object[] arguments,
      final Throwable throwable) {

    final String formattedMessage = MessageFormatter.basicArrayFormat(message, arguments);

    final Throwable cause = throwable != null
        ? throwable
        : MessageFormatter.getThrowableCandidate(arguments);

    LoggerFormat.write(
        level,
        name,
        formattedMessage,
        cause);
  }

  private boolean isEnabled(final Level level) {
    return level.toInt() >= threshold;
  }
}
