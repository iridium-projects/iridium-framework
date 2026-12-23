package cc.asylum.iridium.core.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ServiceUtilsTest {

  public interface SampleSpi {
    String id();
  }

  public static final class SampleSpiImpl implements SampleSpi {
    @Override
    public String id() {
      return "ok";
    }
  }

  public interface MissingSpi {
  }

  @Test
  void findFirstAndLoadRequiredHandleMissingProvider() {
    assertTrue(ServiceUtils.findFirst(MissingSpi.class).isEmpty());

    final IllegalStateException defaultEx = assertThrows(
        IllegalStateException.class,
        () -> ServiceUtils.loadRequired(MissingSpi.class)
    );
    assertEquals("No MissingSpi implementation on classpath", defaultEx.getMessage());

    final IllegalStateException customEx = assertThrows(
        IllegalStateException.class,
        () -> ServiceUtils.loadRequired(MissingSpi.class, "custom missing")
    );
    assertEquals("custom missing", customEx.getMessage());
  }

  @Test
  void loadsProvidersFromExplicitAndContextClassLoader(@TempDir final Path tempDir) throws Exception {
    final Path serviceFile = tempDir.resolve("META-INF/services/" + SampleSpi.class.getName());
    Files.createDirectories(serviceFile.getParent());
    Files.writeString(serviceFile, SampleSpiImpl.class.getName() + "\n");

    final Thread thread = Thread.currentThread();
    final ClassLoader original = thread.getContextClassLoader();
    try (URLClassLoader loader = new URLClassLoader(new URL[] {tempDir.toUri().toURL()}, original)) {
      final List<SampleSpi> explicit = ServiceUtils.loadAll(SampleSpi.class, loader);
      assertEquals(1, explicit.size());
      assertInstanceOf(SampleSpiImpl.class, explicit.getFirst());

      thread.setContextClassLoader(loader);
      assertTrue(ServiceUtils.findFirst(SampleSpi.class).isPresent());
      assertEquals("ok", ServiceUtils.loadRequired(SampleSpi.class).id());
      assertEquals(1, ServiceUtils.loadAll(SampleSpi.class).size());
    } finally {
      thread.setContextClassLoader(original);
    }
  }
}
