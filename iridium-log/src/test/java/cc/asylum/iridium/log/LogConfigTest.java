package cc.asylum.iridium.log;

import cc.asylum.iridium.config.Config;
import cc.asylum.iridium.core.bean.BeanPool;
import cc.asylum.iridium.core.bean.BeanRegistrar;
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
    Configurator.setLevel("cc.asylum.iridium.log.demo", originalRootLevel);
    Configurator.setLevel("cc.asylum.iridium.log.demo.deep", originalRootLevel);
    Configurator.setLevel("com.example.service", originalRootLevel);
  }

  @Test
  void appliesRootAndPerLoggerLevelsFromApplicationYamlViaBeanPool() throws Exception {
    Files.writeString(temp.resolve("application.yaml"), """
        iridium:
          log:
            root: WARN
            level:
              cc.asylum.iridium.log.demo: DEBUG
              cc.asylum.iridium.log.demo.deep: TRACE
        """);

    initializeInIsolatedContext(new String[0]);

    assertEquals(Level.WARN, LogManager.getRootLogger().getLevel());
    assertEquals(Level.DEBUG, LogManager.getLogger("cc.asylum.iridium.log.demo").getLevel());
    assertEquals(Level.TRACE, LogManager.getLogger("cc.asylum.iridium.log.demo.deep").getLevel());
    assertTrue(LoggerFactory.getLogger("cc.asylum.iridium.log.demo").isDebugEnabled());
    assertFalse(LoggerFactory.getLogger("cc.asylum.iridium.log.demo").isTraceEnabled());
    assertTrue(LoggerFactory.getLogger("cc.asylum.iridium.log.demo.deep").isTraceEnabled());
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
              cc.asylum.iridium.log.demo: WARN
        """);
    Files.writeString(temp.resolve("application-dev.yaml"), """
        iridium:
          log:
            root: DEBUG
            level:
              cc.asylum.iridium.log.demo: DEBUG
        """);

    initializeInIsolatedContext(new String[] {
        "--iridium.profiles=dev",
        "--iridium.log.level.cc.asylum.iridium.log.demo=TRACE"
    });

    assertEquals(Level.DEBUG, LogManager.getRootLogger().getLevel());
    assertEquals(Level.TRACE, LogManager.getLogger("cc.asylum.iridium.log.demo").getLevel());
  }

  @Test
  void generatedRegistrarIsDiscoverableViaServiceLoader() {
    final boolean found = ServiceLoader.load(BeanRegistrar.class).stream()
        .anyMatch(p -> p.type().getName().startsWith("cc.asylum.iridium.log.gen.bean."));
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
        if (name.startsWith("cc.asylum.iridium.config.")
            || name.startsWith("cc.asylum.iridium.core.bean.")
            || name.equals(LogConfig.class.getName())
            || name.equals(LogConfigurer.class.getName())
            || name.startsWith("cc.asylum.iridium.log.gen.")) {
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
