package io.iridium4j.event;

/**
 * Storage backend contract for caching entries by cache name and key.
 */
public interface CacheBackend {

  /**
   * Stores an entry in the cache backend.
   *
   * @param cacheEntry the cache entry to store
   * @param <T>        the cached value type
   */
  <T> void put(final CacheEntry<T> cacheEntry);

  /**
   * Retrieves an entry from the specified cache by key.
   *
   * @param cache the cache name
   * @param key   the entry key
   * @param <T>   the expected value type
   */
  <T> void get(final String cache, final String key);
}
