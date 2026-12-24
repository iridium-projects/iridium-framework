package cc.asylum.iridium.core.util;

import cc.asylum.iridium.core.annotation.Internal;

import java.util.List;
import java.util.Optional;
import java.util.ServiceLoader;

/**
 * Helpers for discovering providers via {@link ServiceLoader}.
 */
@Internal
public final class ServiceUtils {

  private ServiceUtils() {
  }

  /**
   * Returns the first discovered provider for the given service type.
   *
   * @param type the service interface or class
   * @param <T> the service type
   * @return the first provider, or empty when none is registered
   */
  public static <T> Optional<T> findFirst(final Class<T> type) {
    final Optional<T> found = ServiceLoader.load(type).findFirst();
    if (found.isPresent()) {
      return found;
    }
    return ServiceLoader.load(type, type.getClassLoader()).findFirst();
  }

  /**
   * Returns the first discovered provider for the given service type or throws
   * an {@link IllegalStateException} when none is present.
   *
   * @param type the service interface or class
   * @param <T> the service type
   * @return the discovered provider
   * @throws IllegalStateException if no provider is registered
   */
  public static <T> T loadRequired(final Class<T> type) {
    return loadRequired(type, "No " + type.getSimpleName() + " implementation on classpath");
  }

  /**
   * Returns the first discovered provider for the given service type or throws
   * an {@link IllegalStateException} with the given message when none is present.
   *
   * @param type the service interface or class
   * @param message the exception message when missing
   * @param <T> the service type
   * @return the discovered provider
   * @throws IllegalStateException if no provider is registered
   */
  public static <T> T loadRequired(final Class<T> type, final String message) {
    return findFirst(type).orElseThrow(() -> new IllegalStateException(message));
  }

  /**
   * Loads all discovered providers for the given service type using the default
   * class loader.
   *
   * @param type the service interface or class
   * @param <T> the service type
   * @return an immutable list of discovered providers
   */
  public static <T> List<T> loadAll(final Class<T> type) {
    return ServiceLoader.load(type).stream().map(ServiceLoader.Provider::get).toList();
  }

  /**
   * Loads all discovered providers for the given service type using the
   * specified class loader.
   *
   * @param type the service interface or class
   * @param classLoader the class loader to search
   * @param <T> the service type
   * @return an immutable list of discovered providers
   */
  public static <T> List<T> loadAll(final Class<T> type, final ClassLoader classLoader) {
    return ServiceLoader.load(type, classLoader).stream().map(ServiceLoader.Provider::get).toList();
  }
}
