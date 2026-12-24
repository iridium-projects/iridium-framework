package cc.asylum.iridium.core.util;

import cc.asylum.iridium.core.annotation.Internal;
import cc.asylum.iridium.core.result.Result;

import java.io.IOException;
import java.net.URL;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;

/**
 * Helpers for resolving the active {@link ClassLoader}.
 */
@Internal
public final class ClassLoaderUtils {

  private ClassLoaderUtils() {
  }

  /**
   * Returns the current thread's context class loader, falling back to the
   * system class loader when absent.
   *
   * @return the resolved class loader
   */
  public static ClassLoader current() {
    final ClassLoader context = Thread.currentThread().getContextClassLoader();
    return context != null ? context : ClassLoader.getSystemClassLoader();
  }

  /**
   * Returns the current thread's context class loader, falling back to the
   * anchor class's loader and then the system class loader when absent.
   *
   * @param anchor the class whose loader is used as fallback, may be {@code null}
   * @return the resolved class loader
   */
  public static ClassLoader current(final Class<?> anchor) {
    final ClassLoader context = Thread.currentThread().getContextClassLoader();
    if (context != null) {
      return context;
    }
    if (anchor != null && anchor.getClassLoader() != null) {
      return anchor.getClassLoader();
    }
    return ClassLoader.getSystemClassLoader();
  }

  /**
   * Enumerates all classpath resources matching {@code path} via {@code loader}.
   *
   * @param loader the class loader to search
   * @param path the resource path
   * @return an immutable list of matching resource URLs, or an {@link IOException}
   */
  public static Result<List<URL>, IOException> resources(final ClassLoader loader, final String path) {
    return Result.of(() -> {
      final Enumeration<URL> found = loader.getResources(path);
      final List<URL> urls = new ArrayList<>();
      while (found.hasMoreElements()) {
        urls.add(found.nextElement());
      }
      return List.copyOf(urls);
    });
  }

  /**
   * Checks whether a String is a class resource
   *
   * @param name String which will be checked
   * @return whether the String is a class resource
   */
  public static boolean isClassResource(final String name) {
    return name != null && name.endsWith(".class");
  }
}
