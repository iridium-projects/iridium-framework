package io.iridium4j.log;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.Appender;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.impl.Log4jLogEvent;
import org.apache.logging.log4j.core.layout.PatternLayout;
import org.apache.logging.log4j.message.SimpleMessage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class DefaultLogLayoutTest {

  @Test
  void escapesCrLfInLogMessagesToSingleLine() {
    final PatternLayout layout = this.consoleLayout();
    final LogEvent event = Log4jLogEvent.newBuilder()
      .setLoggerName("io.iridium4j.log.SecurityAudit")
      .setLevel(Level.WARN)
      .setMessage(new SimpleMessage("bad param\r\n2026-12-26 00:00:00.000 INFO  [main] Auth - forged\nnext\rline"))
      .build();

    final String rendered = layout.toSerializable(event);
    final String body = this.stripSingleTrailingNewline(rendered);

    assertFalse(body.contains("\n"), "Expected LF to be escaped: " + body);
    assertFalse(body.contains("\r"), "Expected CR to be escaped: " + body);
    assertTrue(body.contains("bad param\\r\\n2026-12-26 00:00:00.000 INFO  [main] Auth - forged\\nnext\\rline"));
  }

  @Test
  void escapesCrLfInThrownExceptionMessagesAndStackTracesToSingleLine() {
    final PatternLayout layout = this.consoleLayout();
    final IllegalStateException cause = new IllegalStateException("root\ncause\rdetails");
    final IllegalArgumentException thrown = new IllegalArgumentException("upstream\r\nFORGED_ENTRY", cause);
    final LogEvent event = Log4jLogEvent.newBuilder()
      .setLoggerName("io.iridium4j.log.SecurityAudit")
      .setLevel(Level.ERROR)
      .setMessage(new SimpleMessage("request failed"))
      .setThrown(thrown)
      .build();

    final String rendered = layout.toSerializable(event);
    final String body = this.stripSingleTrailingNewline(rendered);

    assertFalse(body.contains("\n"), "Expected stack trace and exception LF to be escaped: " + body);
    assertFalse(body.contains("\r"), "Expected stack trace and exception CR to be escaped: " + body);
    assertTrue(body.contains("request failed"));
    assertTrue(body.contains("IllegalArgumentException: upstream\\r\\nFORGED_ENTRY"));
    assertTrue(body.contains("Caused by: java.lang.IllegalStateException: root\\ncause\\rdetails"));
  }

  private PatternLayout consoleLayout() {
    final LoggerContext context = (LoggerContext) LogManager.getContext(false);
    final Appender console = context.getConfiguration().getAppender("Console");
    assertNotNull(console, "Expected default Console appender");
    return assertInstanceOf(PatternLayout.class, console.getLayout());
  }

  private String stripSingleTrailingNewline(final String rendered) {
    final String lineSeparator = System.lineSeparator();
    assertTrue(rendered.endsWith(lineSeparator), "Expected single trailing line separator");
    return rendered.substring(0, rendered.length() - lineSeparator.length());
  }
}
