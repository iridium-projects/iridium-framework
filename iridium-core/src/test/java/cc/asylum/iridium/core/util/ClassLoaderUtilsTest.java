package cc.asylum.iridium.core.util;

import org.junit.jupiter.api.Test;

import java.net.URL;
import java.net.URLClassLoader;

import static org.junit.jupiter.api.Assertions.assertSame;

final class ClassLoaderUtilsTest {

  @Test
  void prefersContextClassLoaderAndFallsBack() throws Exception {
    final Thread thread = Thread.currentThread();
    final ClassLoader original = thread.getContextClassLoader();
    try (URLClassLoader custom = new URLClassLoader(new URL[0], original)) {
      thread.setContextClassLoader(custom);
      assertSame(custom, ClassLoaderUtils.current());
      assertSame(custom, ClassLoaderUtils.current(ClassLoaderUtilsTest.class));

      thread.setContextClassLoader(null);
      assertSame(ClassLoader.getSystemClassLoader(), ClassLoaderUtils.current());
      assertSame(ClassLoaderUtilsTest.class.getClassLoader(), ClassLoaderUtils.current(ClassLoaderUtilsTest.class));
      assertSame(ClassLoader.getSystemClassLoader(), ClassLoaderUtils.current(null));
    } finally {
      thread.setContextClassLoader(original);
    }
  }
}
