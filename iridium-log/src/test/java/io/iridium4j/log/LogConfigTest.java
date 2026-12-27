package io.iridium4j.log;

import io.iridium4j.config.Config;
import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.bean.BeanRegistrar;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.config.Configurator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ServiceLoader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class LogConfigTest {

  @TempDir
  Path temp;

  private Level originalRootLevel;

  @BeforeEach
  void captureRootLevel() {
    originalRootLevel = LogManager.getRootLogger().getLevel();
  }

  @AfterEach
  void restoreLogLevels() {
    Configurator.setRootLevel(originalRootLevel);
    Configurator.setLevel("io.iridium4j.log.demo", originalRootLevel);
    Configurator.setLevel("io.iridium4j.log.demo.deep", originalRootLevel);
    Configurator.setLevel("com.example.service", originalRootLevel);
  }

  @Test
  void appliesRootAndPerLoggerLevelsFromApplicationYamlViaBeanPool() throws Exception {
    Files.writeString(temp.resolve("application.yaml"), """
        iridium:
          log:
            root: WARN
            level:
              io.iridium4j.log.demo: DEBUG
              io.iridium4j.log.demo.deep: TRACE
        """);

    initializeInIsolatedContext(new String[0]);

    assertEquals(Level.WARN, LogManager.getRootLogger().getLevel());
    assertEquals(Level.DEBUG, LogManager.getLogger("io.iridium4j.log.demo").getLevel());
    assertEquals(Level.TRACE, LogManager.getLogger("io.iridium4j.log.demo.deep").getLevel());
    assertTrue(LoggerFactory.getLogger("io.iridium4j.log.demo").isDebugEnabled());
    assertFalse(LoggerFactory.getLogger("io.iridium4j.log.demo").isTraceEnabled());
    assertTrue(LoggerFactory.getLogger("io.iridium4j.log.demo.deep").isTraceEnabled());
  }

  @Test
  void supportsRootInsideLevelMapAndNestedPackages() throws Exception {
    Files.writeString(temp.resolve("application.yaml"), """
        iridium:
          log:
            level:
              root: ERROR
              com:
                example:
                  service: DEBUG
        """);

    initializeInIsolatedContext(new String[0]);

    assertEquals(Level.ERROR, LogManager.getRootLogger().getLevel());
    assertEquals(Level.DEBUG, LogManager.getLogger("com.example.service").getLevel());
  }

  @Test
  void cliArgumentsAndProfilesOverrideApplicationYaml() throws Exception {
    Files.writeString(temp.resolve("application.yaml"), """
        iridium:
          log:
            root: INFO
            level:
              io.iridium4j.log.demo: WARN
        """);
    Files.writeString(temp.resolve("application-dev.yaml"), """
        iridium:
          log:
            root: DEBUG
            level:
              io.iridium4j.log.demo: DEBUG
        """);

    initializeInIsolatedContext(new String[] {
        "--iridium.profiles=dev",
        "--iridium.log.level.io.iridium4j.log.demo=TRACE"
    });

    assertEquals(Level.DEBUG, LogManager.getRootLogger().getLevel());
    assertEquals(Level.TRACE, LogManager.getLogger("io.iridium4j.log.demo").getLevel());
  }

  @Test
  void generatedRegistrarIsDiscoverableViaServiceLoader() {
    final boolean found = ServiceLoader.load(BeanRegistrar.class).stream()
        .anyMatch(p -> p.type().getName().startsWith("io.iridium4j.log.gen.")
            && p.type().getName().endsWith(".bean.BeanRegistrarGenerated"));
    assertTrue(found, "Expected generated BeanRegistrar for iridium-log");
  }

  private void initializeInIsolatedContext(final String[] args) throws Exception {
    final ClassLoader parent = LogLevels.class.getClassLoader();
    try (URLClassLoader loader = new URLClassLoader(new URL[] {
        temp.toUri().toURL(),
        Config.class.getProtectionDomain().getCodeSource().getLocation(),
        BeanPool.class.getProtectionDomain().getCodeSource().getLocation(),
        LogConfig.class.getProtectionDomain().getCodeSource().getLocation()
    }, parent) {
      @Override
      protected Class<?> loadClass(final String name, final boolean resolve) throws ClassNotFoundException {
        if (name.startsWith("io.iridium4j.config.")
            || name.startsWith("io.iridium4j.core.bean.")
            || name.equals(LogConfig.class.getName())
            || name.equals(LogConfigurer.class.getName())
            || name.startsWith("io.iridium4j.log.gen.")) {
          Class<?> loaded = findLoadedClass(name);
          if (loaded == null) {
            loaded = findClass(name);
          }
          if (resolve) {
            resolveClass(loaded);
          }
          return loaded;
        }
        return super.loadClass(name, resolve);
      }
    }) {
      final Thread thread = Thread.currentThread();
      final ClassLoader previous = thread.getContextClassLoader();
      thread.setContextClassLoader(loader);
      try {
        final Class<?> configClass = loader.loadClass(Config.class.getName());
        configClass.getMethod("prepare", String[].class).invoke(null, (Object) args);

        final Class<?> beanPoolClass = loader.loadClass(BeanPool.class.getName());
        beanPoolClass.getMethod("initialize").invoke(null);
        final Object pool = beanPoolClass.getMethod("instance").invoke(null);
        assertNotNull(beanPoolClass.getMethod("get", Class.class)
            .invoke(pool, loader.loadClass(LogConfigurer.class.getName())));
      } finally {
        thread.setContextClassLoader(previous);
      }
    }
  }
}
