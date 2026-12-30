package io.iridium4j.cache;

import io.iridium4j.core.component.Component;
import io.iridium4j.core.component.DefaultBean;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe in-memory {@link CacheBackend} backed by nested
 * {@link ConcurrentHashMap} instances with lazy TTL eviction on reads.
 *
 * <p>Registered as a {@link DefaultBean} so applications can supply their own
 * {@link CacheBackend} {@link Component} without explicit configuration.
 */
@Component
@DefaultBean
public final class InMemoryCacheBackend implements CacheBackend {

  private final ConcurrentHashMap<String, ConcurrentHashMap<String, CacheEntry<?>>> caches = new ConcurrentHashMap<>();

  @Override
  @SuppressWarnings("unchecked")
  public <T> Optional<CacheEntry<T>> get(final String cache, final String key) {
    Objects.requireNonNull(cache, "cache must not be null");
    Objects.requireNonNull(key, "key must not be null");

    final ConcurrentHashMap<String, CacheEntry<?>> entries = this.caches.get(cache);
    if (entries == null) {
      return Optional.empty();
    }

    final CacheEntry<?> entry = entries.get(key);
    if (entry == null) {
      return Optional.empty();
    }
    if (entry.isExpired(Instant.now())) {
      entries.remove(key, entry);
      return Optional.empty();
    }
    return Optional.of((CacheEntry<T>) entry);
  }

  @Override
  public <T> void put(final CacheEntry<T> entry) {
    Objects.requireNonNull(entry, "entry must not be null");
    this.caches.computeIfAbsent(entry.cache(), ignored -> new ConcurrentHashMap<>())
      .put(entry.key(), entry);
  }

  @Override
  public void evict(final String cache, final String key) {
    Objects.requireNonNull(cache, "cache must not be null");
    Objects.requireNonNull(key, "key must not be null");
    final ConcurrentHashMap<String, CacheEntry<?>> entries = this.caches.get(cache);
    if (entries != null) {
      entries.remove(key);
    }
  }

  @Override
  public void clear(final String cache) {
    Objects.requireNonNull(cache, "cache must not be null");
    final ConcurrentHashMap<String, CacheEntry<?>> entries = this.caches.get(cache);
    if (entries != null) {
      entries.clear();
    }
  }
}
