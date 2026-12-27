package io.iridium4j.log;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.config.Configurator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class LogLevelsTest {

  private Level originalRootLevel;

  @BeforeEach
  void captureRootLevel() {
    originalRootLevel = LogManager.getRootLogger().getLevel();
  }

  @AfterEach
  void restoreRootLevel() {
    Configurator.setRootLevel(originalRootLevel);
    final LoggerContext context = (LoggerContext) LogManager.getContext(false);
    context.getConfiguration().removeLogger("io.iridium4j.log.sample");
    context.getConfiguration().removeLogger("io.iridium4j.log.sample.child");
    context.updateLoggers();
  }

  @Test
  void slf4jBindsToLog4j2WithDefaultConfiguration() {
    assertEquals(
        "org.apache.logging.slf4j.Log4jLoggerFactory",
        LoggerFactory.getILoggerFactory().getClass().getName());

    final LoggerContext context = (LoggerContext) LogManager.getContext(false);
    assertTrue(context.getConfiguration().getAppenders().containsKey("Console"));
    assertFalse(context.getConfiguration().isShutdownHookEnabled());
  }

  @Test
  void componentPropertiesDisablesLog4jShutdownHookByDefault() throws Exception {
    final Properties properties = new Properties();
    try (InputStream stream = LogLevels.class.getClassLoader().getResourceAsStream("log4j2.component.properties")) {
      assertTrue(stream != null, "Expected log4j2.component.properties on classpath");
      properties.load(stream);
    }
    assertEquals("false", properties.getProperty("log4j.shutdownHookEnabled"));
  }

  @Test
  void parseSupportsStandardLevelsAndAliases() {
    assertEquals(Optional.of(Level.ALL), LogLevels.parse("all"));
    assertEquals(Optional.of(Level.TRACE), LogLevels.parse("TRACE"));
    assertEquals(Optional.of(Level.DEBUG), LogLevels.parse(" debug "));
    assertEquals(Optional.of(Level.INFO), LogLevels.parse("Info"));
    assertEquals(Optional.of(Level.WARN), LogLevels.parse("WARN"));
    assertEquals(Optional.of(Level.WARN), LogLevels.parse("warning"));
    assertEquals(Optional.of(Level.ERROR), LogLevels.parse("ERROR"));
    assertEquals(Optional.of(Level.FATAL), LogLevels.parse("fatal"));
    assertEquals(Optional.of(Level.OFF), LogLevels.parse("OFF"));
    assertEquals(Optional.of(Level.OFF), LogLevels.parse("none"));
    assertEquals(Optional.empty(), LogLevels.parse(null));
    assertEquals(Optional.empty(), LogLevels.parse("   "));
    assertEquals(Optional.empty(), LogLevels.parse("NOT_A_LEVEL"));
  }

  @Test
  void setRootUpdatesRootAndInheritedLoggers() {
    LogLevels.setRoot("DEBUG");
    assertEquals(Level.DEBUG, LogManager.getRootLogger().getLevel());

    final Logger logger = LoggerFactory.getLogger("io.iridium4j.log.inherited");
    assertTrue(logger.isDebugEnabled());
    assertFalse(logger.isTraceEnabled());

    LogLevels.setRoot("ERROR");
    assertEquals(Level.ERROR, LogManager.getRootLogger().getLevel());
    assertFalse(logger.isWarnEnabled());
    assertTrue(logger.isErrorEnabled());
  }

  @Test
  void setUpdatesIndividualLoggerAndRootAlias() {
    LogLevels.set("root", "WARN");
    assertEquals(Level.WARN, LogManager.getRootLogger().getLevel());

    LogLevels.set("io.iridium4j.log.sample", "TRACE");
    final Logger sample = LoggerFactory.getLogger("io.iridium4j.log.sample");
    final Logger child = LoggerFactory.getLogger("io.iridium4j.log.sample.child");

    assertTrue(sample.isTraceEnabled());
    assertTrue(child.isTraceEnabled());
  }

  @Test
  void applySetsRootAndPerLoggerLevelsAndIgnoresInvalidEntries() {
    final Map<String, String> levels = new LinkedHashMap<>();
    levels.put("root", "WARN");
    levels.put("io.iridium4j.log.sample", "DEBUG");
    levels.put("io.iridium4j.log.sample.child", "TRACE");
    levels.put("io.iridium4j.log.ignored", "BOGUS");

    LogLevels.apply(null, levels);

    assertEquals(Level.WARN, LogManager.getRootLogger().getLevel());
    assertEquals(Level.DEBUG, LogManager.getLogger("io.iridium4j.log.sample").getLevel());
    assertEquals(Level.TRACE, LogManager.getLogger("io.iridium4j.log.sample.child").getLevel());

    final Logger child = LoggerFactory.getLogger("io.iridium4j.log.sample.child");
    assertTrue(child.isTraceEnabled());
  }

  @Test
  void applyExplicitRootTakesPrecedenceOverRootEntryInMap() {
    LogLevels.apply("ERROR", Map.of("root", "DEBUG"));
    assertEquals(Level.ERROR, LogManager.getRootLogger().getLevel());
  }
}
