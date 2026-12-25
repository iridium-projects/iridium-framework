package io.iridium4j.event;

public interface CacheBackend {

  <T> void put(final CacheEntry<T> cacheEntry);

  <T> void get(final String cache, final String key);
}
