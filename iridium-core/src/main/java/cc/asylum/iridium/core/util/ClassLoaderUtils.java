package cc.asylum.iridium.core.util;

import cc.asylum.iridium.core.annotation.Internal;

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
}
