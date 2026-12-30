package io.iridium4j.cache;

import io.iridium4j.core.annotation.Spi;

import java.util.Optional;

/**
 * Storage backend contract for caching entries by cache name and key.
 *
 * <p>Applications may override the built-in {@link InMemoryCacheBackend} by
 * registering any {@code @Component} implementing {@code CacheBackend}.
 */
@Spi
public interface CacheBackend {

  /**
   * Retrieves a non-expired entry from the specified cache by key.
   *
   * @param cache the cache name
   * @param key   the entry key
   * @param <T>   the expected value type
   * @return the cached entry, or {@link Optional#empty()} when absent or expired
   */
  <T> Optional<CacheEntry<T>> get(final String cache, final String key);

  /**
   * Stores an entry in the cache backend.
   *
   * @param entry the entry to store
   * @param <T>   the cached value type
   */
  <T> void put(final CacheEntry<T> entry);

  /**
   * Removes a single key from the specified cache.
   *
   * @param cache the cache name
   * @param key   the entry key
   */
  void evict(final String cache, final String key);

  /**
   * Clears every entry from the specified cache.
   *
   * @param cache the cache name
   */
  void clear(final String cache);
}
